package com.mohar.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mohar.app.data.db.CategoryEntity
import com.mohar.app.data.db.CategoryType
import com.mohar.app.data.db.CustomParserRuleEntity
import com.mohar.app.data.db.DefaultSeedData
import com.mohar.app.data.db.RecurringBillEntity
import com.mohar.app.data.db.TransactionType
import com.mohar.app.data.parser.NepalParserRegistry
import com.mohar.app.ui.MoharUiState
import com.mohar.app.ui.components.LedgerCard
import com.mohar.app.ui.components.TabularAmountText
import com.mohar.app.ui.components.categoryIconFor
import com.mohar.app.ui.components.rememberMoharHaptics
import com.mohar.app.ui.theme.MoharTheme
import com.mohar.app.util.CurrencyFormatter
import com.mohar.app.util.bsdate.CalendarMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParserTestBenchScreen(
    uiState: MoharUiState,
    onSaveCustomRule: (CustomParserRuleEntity) -> Unit,
    onDeleteCustomRule: (String) -> Unit,
    onSendSampleToInbox: (sender: String, body: String) -> Unit,
    onBack: () -> Unit
) {
    val haptics = rememberMoharHaptics()
    var senderInput by remember { mutableStateOf("NABIL_ALERT") }
    var smsInput by remember {
        mutableStateOf(
            "Dear Customer, Your A/c XXXX4821 has been debited by NPR 1,450.00 on 2026-12-26 for Fonepay QR payment to Himalayan Java Coffee. Ref: FP9928371. Avail Bal: NPR 42,500.00"
        )
    }
    var showAddRuleDialog by remember { mutableStateOf(false) }

    val parsed = remember(senderInput, smsInput, uiState.customParserRules) {
        NepalParserRegistry.parse(
            sender = senderInput,
            body = smsInput,
            customRules = uiState.customParserRules
        )
    }

    val samples = remember {
        listOf(
            "eSewa" to ("eSewa" to "You have paid NPR 650.00 to Bhat-Bhateni Supermarket via eSewa. Ref: ESW88312A"),
            "Khalti" to ("Khalti" to "Payment of Rs. 1,200.00 to WorldLink Communications was successful. Txn ID: KHL77219"),
            "Nabil Debit" to ("NABIL" to "Your A/c XX4821 is debited by NPR 3,500.00 for Fonepay payment to Daraz Nepal. Ref: NB8821"),
            "Global IME Credit" to ("GlobalIME" to "Your A/c XXX1109 has been credited by NPR 85,000.00 from Tech Nepal Pvt Ltd Salary. Ref: CIPS4410"),
            "Load eSewa" to ("NICASIA" to "Your A/c XX9012 is debited by NPR 5,000.00 for Load eSewa. Ref: NIC55102"),
            "ATM Cash" to ("EverestBank" to "Your A/c XX3310 debited NPR 10,000.00 for ATM Cash Withdrawal at New Road. Ref: ATM9912")
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Parser Test Bench") },
                navigationIcon = {
                    IconButton(onClick = { haptics.tap(); onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { haptics.tap(); showAddRuleDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Add regex rule")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = "Quick Samples",
                    style = MaterialTheme.typography.labelLarge,
                    color = MoharTheme.colors.textSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    samples.forEach { (label, pair) ->
                        SuggestionChip(
                            onClick = {
                                haptics.tap()
                                senderInput = pair.first
                                smsInput = pair.second
                            },
                            label = { Text(label) }
                        )
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = senderInput,
                    onValueChange = { senderInput = it },
                    label = { Text("Sender / App Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                OutlinedTextField(
                    value = smsInput,
                    onValueChange = { smsInput = it },
                    label = { Text("Paste Bank / Wallet SMS or Notification") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Live Parse Output Card
            item {
                LedgerCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (parsed != null) "Matched: ${parsed.parserName}" else "No Parser Match",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (parsed != null) MoharTheme.colors.income else MoharTheme.colors.expense
                        )
                        if (parsed != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Amount", style = MaterialTheme.typography.bodySmall, color = MoharTheme.colors.textSecondary)
                                TabularAmountText(paisa = parsed.amountPaisa, style = MaterialTheme.typography.titleSmall)
                            }
                            ParsedFieldRow("Type", parsed.type.name + if (parsed.isSelfTransfer) " (Self-Transfer)" else "")
                            ParsedFieldRow("Account", parsed.accountSource + if (parsed.accountLast4.isNotBlank()) " (••${parsed.accountLast4})" else "")
                            parsed.toAccountHint?.let { ParsedFieldRow("To Account", it) }
                            ParsedFieldRow("Counterparty", parsed.counterparty.ifBlank { "—" })
                            ParsedFieldRow("Remarks", parsed.remarks.ifBlank { "—" })
                            ParsedFieldRow("Payment Method", parsed.paymentMethod.ifBlank { "—" })
                            ParsedFieldRow("Reference ID", parsed.referenceId.ifBlank { "—" })

                            Spacer(modifier = Modifier.height(6.dp))
                            Button(
                                onClick = {
                                    haptics.confirm()
                                    onSendSampleToInbox(senderInput, smsInput)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Simulate Capture into Review Inbox")
                            }
                        } else {
                            Text(
                                text = "Add a custom regex rule below to support this bank or cooperative SMS format.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MoharTheme.colors.textSecondary
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Custom Regex Rules (${uiState.customParserRules.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedButton(onClick = { haptics.tap(); showAddRuleDialog = true }) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Rule")
                    }
                }
            }

            items(uiState.customParserRules, key = { it.id }) { rule ->
                LedgerCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rule.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "${rule.transactionType.name} · ${rule.accountHint.ifBlank { "Any account" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MoharTheme.colors.textSecondary
                            )
                            Text(
                                text = rule.pattern,
                                style = MaterialTheme.typography.bodySmall,
                                color = MoharTheme.colors.textSecondary
                            )
                        }
                        IconButton(onClick = { haptics.reject(); onDeleteCustomRule(rule.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete rule")
                        }
                    }
                }
            }
        }
    }

    if (showAddRuleDialog) {
        AddCustomRuleDialog(
            onDismiss = { showAddRuleDialog = false },
            onSave = { rule ->
                onSaveCustomRule(rule)
                showAddRuleDialog = false
            }
        )
    }
}

@Composable
private fun ParsedFieldRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MoharTheme.colors.textSecondary)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun AddCustomRuleDialog(
    onDismiss: () -> Unit,
    onSave: (CustomParserRuleEntity) -> Unit
) {
    val haptics = rememberMoharHaptics()
    var name by remember { mutableStateOf("") }
    var senderFilter by remember { mutableStateOf("") }
    var pattern by remember { mutableStateOf("""NPR\s*([0-9,]+\.?[0-9]*)\s+paid to\s+([A-Za-z0-9 ]+)""") }
    var accountHint by remember { mutableStateOf("Bank Account") }
    var txType by remember { mutableStateOf(TransactionType.EXPENSE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Custom Regex Rule") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Rule Name") },
                    placeholder = { Text("e.g., Cooperative SMS") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = senderFilter,
                    onValueChange = { senderFilter = it },
                    label = { Text("Sender/Keyword Filter (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pattern,
                    onValueChange = { pattern = it },
                    label = { Text("Regex (Group 1 = Amount, Group 2 = Merchant)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = accountHint,
                    onValueChange = { accountHint = it },
                    label = { Text("Account Name Hint") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TransactionType.entries.forEach { t ->
                        FilterChip(
                            selected = txType == t,
                            onClick = { haptics.tap(); txType = t },
                            label = { Text(t.name) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    haptics.confirm()
                    onSave(
                        CustomParserRuleEntity(
                            name = name.trim(),
                            senderFilter = senderFilter.trim(),
                            pattern = pattern.trim(),
                            transactionType = txType,
                            accountHint = accountHint.trim()
                        )
                    )
                },
                enabled = name.isNotBlank() && pattern.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomCategoriesScreen(
    uiState: MoharUiState,
    onAddCategory: (String, CategoryType, String) -> Unit,
    onDeleteCategory: (CategoryEntity) -> Unit,
    onBack: () -> Unit
) {
    val haptics = rememberMoharHaptics()
    var showAdd by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Categories") },
                navigationIcon = {
                    IconButton(onClick = { haptics.tap(); onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { haptics.tap(); showAdd = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Add category")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(uiState.categories, key = { it.id }) { cat ->
                LedgerCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(categoryIconFor(cat.iconKey), null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cat.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${cat.type.name} · ${if (cat.isDefault) "Default" else "Custom"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MoharTheme.colors.textSecondary
                            )
                        }
                        if (!cat.isDefault) {
                            IconButton(onClick = { haptics.reject(); onDeleteCategory(cat) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var type by remember { mutableStateOf(CategoryType.EXPENSE) }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("New Category") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = type == CategoryType.EXPENSE,
                            onClick = { haptics.tap(); type = CategoryType.EXPENSE },
                            label = { Text("Expense") }
                        )
                        FilterChip(
                            selected = type == CategoryType.INCOME,
                            onClick = { haptics.tap(); type = CategoryType.INCOME },
                            label = { Text("Income") }
                        )
                    }
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Category Name") },
                        placeholder = { Text("e.g., Festivals / Puja, Education") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics.confirm()
                        onAddCategory(name, type, "label")
                        showAdd = false
                    },
                    enabled = name.isNotBlank()
                ) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringBillsScreen(
    uiState: MoharUiState,
    onSaveBill: (RecurringBillEntity) -> Unit,
    onDeleteBill: (String) -> Unit,
    onMarkPaid: (RecurringBillEntity) -> Unit,
    onBack: () -> Unit
) {
    val haptics = rememberMoharHaptics()
    var showAdd by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Recurring Bills") },
                navigationIcon = {
                    IconButton(onClick = { haptics.tap(); onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { haptics.tap(); showAdd = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Add recurring bill")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (uiState.recurringBills.isEmpty()) {
                item {
                    LedgerCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("No recurring bills yet", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Add monthly Rent, WorldLink ISP, NEA Electricity, Khanepani, or SIP reminders powered locally by WorkManager.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MoharTheme.colors.textSecondary
                            )
                        }
                    }
                }
            } else {
                items(uiState.recurringBills, key = { it.id }) { bill ->
                    LedgerCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(bill.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "Day ${bill.dayOfMonth} (${bill.calendarMode.name}) · Remind ${bill.reminderDaysBefore}d before",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MoharTheme.colors.textSecondary
                                    )
                                }
                                TabularAmountText(
                                    paisa = bill.amountPaisa,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MoharTheme.colors.expense
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { haptics.confirm(); onMarkPaid(bill) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Mark Paid (Log Expense)")
                                }
                                IconButton(onClick = { haptics.reject(); onDeleteBill(bill.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete bill")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var title by remember { mutableStateOf("") }
        var amountStr by remember { mutableStateOf("") }
        var dayStr by remember { mutableStateOf("1") }
        var calMode by remember { mutableStateOf(uiState.preferences.calendarMode) }
        val defaultAcc = uiState.accountsWithBalance.firstOrNull()?.account?.id ?: DefaultSeedData.ACCOUNT_BANK_ID

        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Add Recurring Bill") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Bill Name") },
                        placeholder = { Text("e.g., Room Rent, WorldLink, NEA, SIP") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Expected Amount (NPR)") },
                        prefix = { Text("Rs. ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = dayStr,
                        onValueChange = { dayStr = it.filter(Char::isDigit).take(2) },
                        label = { Text("Due Day of Month (1–30)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = calMode == CalendarMode.BS,
                            onClick = { haptics.tap(); calMode = CalendarMode.BS },
                            label = { Text("BS Month") }
                        )
                        FilterChip(
                            selected = calMode == CalendarMode.AD,
                            onClick = { haptics.tap(); calMode = CalendarMode.AD },
                            label = { Text("AD Month") }
                        )
                    }
                }
            },
            confirmButton = {
                val paisa = CurrencyFormatter.parseRupeesStringToPaisa(amountStr) ?: 0L
                val day = (dayStr.toIntOrNull() ?: 1).coerceIn(1, 30)
                TextButton(
                    onClick = {
                        haptics.confirm()
                        onSaveBill(
                            RecurringBillEntity(
                                title = title.trim(),
                                amountPaisa = paisa,
                                categoryId = DefaultSeedData.CAT_UTILITIES_ID,
                                accountId = defaultAcc,
                                dayOfMonth = day,
                                calendarMode = calMode
                            )
                        )
                        showAdd = false
                    },
                    enabled = title.isNotBlank() && paisa > 0L
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}
