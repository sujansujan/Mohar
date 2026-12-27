package com.mohar.app.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mohar.app.data.db.CategoryType
import com.mohar.app.data.db.DefaultSeedData
import com.mohar.app.data.db.TransactionEntity
import com.mohar.app.data.db.TransactionSource
import com.mohar.app.data.db.TransactionStatus
import com.mohar.app.data.db.TransactionType
import com.mohar.app.data.parser.NepalAutoCategorizer
import com.mohar.app.ui.MoharUiState
import com.mohar.app.ui.OcrDraft
import com.mohar.app.ui.components.CompactNumericKeypad
import com.mohar.app.ui.components.LedgerCard
import com.mohar.app.ui.components.MoharIcons
import com.mohar.app.ui.components.categoryIconFor
import com.mohar.app.ui.components.rememberMoharHaptics
import com.mohar.app.ui.theme.MoharTheme
import com.mohar.app.ui.theme.tabular
import com.mohar.app.util.CurrencyFormatter
import com.mohar.app.util.bsdate.BsDateConverter
import java.io.File
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditTransactionScreen(
    uiState: MoharUiState,
    editingTransactionId: String?,
    ocrDraft: OcrDraft?,
    preferCashAccount: Boolean = false,
    loadTransaction: suspend (String) -> TransactionEntity?,
    lookupMerchantCategory: suspend (String) -> String?,
    onSave: (TransactionEntity) -> Unit,
    onDelete: (String) -> Unit,
    onOpenScanner: () -> Unit,
    onBack: () -> Unit
) {
    val haptics = rememberMoharHaptics()
    var existingTx by remember { mutableStateOf<TransactionEntity?>(null) }

    var type by remember { mutableStateOf(TransactionType.EXPENSE) }
    var amountInput by remember { mutableStateOf("") }
    var accountId by remember {
        mutableStateOf(
            if (preferCashAccount) {
                uiState.accountsWithBalance.firstOrNull { it.account.type == com.mohar.app.data.db.AccountType.CASH }?.account?.id
                    ?: DefaultSeedData.ACCOUNT_CASH_ID
            } else {
                uiState.accountsWithBalance.firstOrNull()?.account?.id ?: DefaultSeedData.ACCOUNT_CASH_ID
            }
        )
    }
    var toAccountId by remember {
        mutableStateOf(
            uiState.accountsWithBalance.getOrNull(1)?.account?.id ?: DefaultSeedData.ACCOUNT_ESEWA_ID
        )
    }
    var categoryId by remember { mutableStateOf<String?>(DefaultSeedData.CAT_FOOD_ID) }
    var counterparty by remember { mutableStateOf("") }
    var paymentMethod by remember { mutableStateOf("Cash") }
    var tags by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var timestamp by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var receiptPath by remember { mutableStateOf<String?>(null) }
    var source by remember { mutableStateOf(TransactionSource.MANUAL) }
    var referenceId by remember { mutableStateOf("") }
    var rawText by remember { mutableStateOf("") }
    var showKeypad by remember { mutableStateOf(true) }
    var userManuallyPickedCategory by remember { mutableStateOf(false) }

    // Load existing transaction when editing
    LaunchedEffect(editingTransactionId) {
        if (editingTransactionId != null) {
            val loaded = loadTransaction(editingTransactionId)
            if (loaded != null) {
                existingTx = loaded
                type = loaded.type
                amountInput = CurrencyFormatter.paisaToPlainDecimal(loaded.amountPaisa).removeSuffix(".00")
                accountId = loaded.accountId
                loaded.toAccountId?.let { toAccountId = it }
                categoryId = loaded.categoryId
                counterparty = loaded.counterparty
                paymentMethod = loaded.paymentMethod
                tags = loaded.tags
                note = loaded.note
                timestamp = loaded.timestamp
                receiptPath = loaded.receiptImagePath
                source = loaded.source
                referenceId = loaded.referenceId
                rawText = loaded.rawText
                showKeypad = false
                userManuallyPickedCategory = true
            }
        }
    }

    // Apply OCR draft when coming from Bill Scanner or Share Intent
    LaunchedEffect(ocrDraft) {
        if (ocrDraft != null && editingTransactionId == null) {
            val parsed = ocrDraft.parsed
            type = TransactionType.EXPENSE
            parsed.totalAmountPaisa?.let {
                amountInput = CurrencyFormatter.paisaToPlainDecimal(it).removeSuffix(".00")
            }
            if (parsed.merchantName.isNotBlank()) {
                counterparty = parsed.merchantName
            }
            parsed.dateEpochMillis?.let { timestamp = it }
            if (parsed.panVatNumber.isNotBlank()) {
                note = "PAN/VAT: ${parsed.panVatNumber}"
            }
            if (parsed.paymentMethodHint.isNotBlank()) {
                paymentMethod = parsed.paymentMethodHint
                val matchedAcc = uiState.accountsWithBalance.firstOrNull {
                    it.account.name.contains(parsed.paymentMethodHint, ignoreCase = true)
                }
                if (matchedAcc != null) accountId = matchedAcc.account.id
            }
            receiptPath = ocrDraft.thumbnailPath
            source = TransactionSource.OCR
            rawText = parsed.rawText
            showKeypad = false
        }
    }

    // Smart merchant-to-category memory + Nepali keyword auto-categorizer (chiya, khaja, pathao, kotha, tarkari, etc.)
    LaunchedEffect(counterparty, note, type) {
        if (!userManuallyPickedCategory && type != TransactionType.TRANSFER && (counterparty.trim().length >= 2 || note.trim().length >= 2)) {
            val remembered = if (counterparty.trim().length >= 2) lookupMerchantCategory(counterparty) else null
            val suggested = remembered ?: NepalAutoCategorizer.suggestCategoryId(type, counterparty, note)
            if (suggested != null) {
                categoryId = suggested
            }
        }
    }

    val filteredCategories = remember(uiState.categories, type) {
        when (type) {
            TransactionType.EXPENSE -> uiState.categories.filter { it.type == CategoryType.EXPENSE }
            TransactionType.INCOME -> uiState.categories.filter { it.type == CategoryType.INCOME }
            TransactionType.TRANSFER -> emptyList()
        }
    }

    // Ensure valid category when switching Expense <-> Income
    LaunchedEffect(type, filteredCategories) {
        if (type != TransactionType.TRANSFER && filteredCategories.isNotEmpty()) {
            if (filteredCategories.none { it.id == categoryId }) {
                categoryId = filteredCategories.first().id
            }
        }
    }

    val parsedAmountPaisa = CurrencyFormatter.parseRupeesStringToPaisa(amountInput) ?: 0L
    val activeAccent = when (type) {
        TransactionType.EXPENSE -> MoharTheme.colors.expense
        TransactionType.INCOME -> MoharTheme.colors.income
        TransactionType.TRANSFER -> MoharTheme.colors.transfer
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when {
                            existingTx?.status == TransactionStatus.PENDING -> "Review & Approve"
                            existingTx != null -> "Edit Transaction"
                            else -> "New Entry"
                        },
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (existingTx == null) {
                        IconButton(onClick = {
                            haptics.tap()
                            onOpenScanner()
                        }) {
                            Icon(MoharIcons.DocumentScanner, contentDescription = "Scan bill")
                        }
                    } else {
                        IconButton(onClick = {
                            haptics.reject()
                            onDelete(existingTx!!.id)
                            onBack()
                        }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete",
                                tint = MoharTheme.colors.expense
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1-Tap Expense / Income / Transfer Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    TransactionType.EXPENSE to "Expense",
                    TransactionType.INCOME to "Income",
                    TransactionType.TRANSFER to "Transfer"
                ).forEach { (t, label) ->
                    val selected = type == t
                    val chipColor = when (t) {
                        TransactionType.EXPENSE -> MoharTheme.colors.expense
                        TransactionType.INCOME -> MoharTheme.colors.income
                        TransactionType.TRANSFER -> MoharTheme.colors.transfer
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptics.tap()
                                type = t
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) chipColor else MoharTheme.colors.cardSurface,
                        border = BorderStroke(1.dp, if (selected) chipColor else MoharTheme.colors.divider)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Large Tabular NPR Amount Display
            LedgerCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { showKeypad = !showKeypad }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Amount (NPR)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MoharTheme.colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (amountInput.isEmpty()) "Rs. 0" else "Rs. $amountInput",
                            style = MaterialTheme.typography.displaySmall.tabular(),
                            color = activeAccent
                        )
                        if (parsedAmountPaisa >= 100_000_00L) {
                            Text(
                                text = CurrencyFormatter.formatPaisa(parsedAmountPaisa),
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = MoharTheme.colors.textSecondary
                            )
                        }
                    }
                    IconButton(onClick = { showKeypad = !showKeypad }) {
                        Icon(
                            imageVector = MoharIcons.Dialpad,
                            contentDescription = "Toggle keypad",
                            tint = if (showKeypad) activeAccent else MoharTheme.colors.textSecondary
                        )
                    }
                }
            }

            if (showKeypad) {
                CompactNumericKeypad(
                    onKeyPress = { key ->
                        if (key.startsWith("+")) {
                            val addRs = key.drop(1).toLongOrNull() ?: 0L
                            val currentPaisa = CurrencyFormatter.parseRupeesStringToPaisa(amountInput) ?: 0L
                            val nextPaisa = currentPaisa + addRs * 100L
                            amountInput = CurrencyFormatter.paisaToPlainDecimal(nextPaisa).removeSuffix(".00")
                        } else if (key == ".") {
                            if (!amountInput.contains(".")) {
                                amountInput = if (amountInput.isEmpty()) "0." else "$amountInput."
                            }
                        } else {
                            val parts = amountInput.split(".")
                            if (parts.size == 2 && parts[1].length >= 2) return@CompactNumericKeypad
                            if (amountInput.length < 11) {
                                amountInput = if (amountInput == "0") key else amountInput + key
                            }
                        }
                    },
                    onBackspace = {
                        if (amountInput.isNotEmpty()) amountInput = amountInput.dropLast(1)
                    },
                    onClear = { amountInput = "" }
                )
            }

            // Counterparty (with Smart Merchant-to-Category Memory)
            OutlinedTextField(
                value = counterparty,
                onValueChange = {
                    counterparty = it
                    userManuallyPickedCategory = false
                },
                label = {
                    Text(
                        when (type) {
                            TransactionType.EXPENSE -> "Paid to / Merchant"
                            TransactionType.INCOME -> "Received from / Source"
                            TransactionType.TRANSFER -> "Transfer description"
                        }
                    )
                },
                placeholder = { Text("e.g., Bhat-Bhateni, Himalayan Java, NEA") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Account Picker
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (type == TransactionType.TRANSFER) "From Account" else "Account",
                    style = MaterialTheme.typography.labelLarge,
                    color = MoharTheme.colors.textSecondary
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    uiState.accountsWithBalance.forEach { acc ->
                        FilterChip(
                            selected = accountId == acc.account.id,
                            onClick = {
                                haptics.tap()
                                accountId = acc.account.id
                                if (paymentMethod.isBlank() || paymentMethod == "Cash") {
                                    paymentMethod = acc.account.name
                                }
                            },
                            label = { Text(acc.account.name) }
                        )
                    }
                }
            }

            if (type == TransactionType.TRANSFER) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "To Account",
                        style = MaterialTheme.typography.labelLarge,
                        color = MoharTheme.colors.textSecondary
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        uiState.accountsWithBalance
                            .filter { it.account.id != accountId }
                            .forEach { acc ->
                                FilterChip(
                                    selected = toAccountId == acc.account.id,
                                    onClick = { toAccountId = acc.account.id },
                                    label = { Text(acc.account.name) }
                                )
                            }
                    }
                }
            } else {
                // Category Picker
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Category",
                        style = MaterialTheme.typography.labelLarge,
                        color = MoharTheme.colors.textSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        filteredCategories.forEach { cat ->
                            FilterChip(
                                selected = categoryId == cat.id,
                                onClick = {
                                    haptics.tap()
                                    categoryId = cat.id
                                    userManuallyPickedCategory = true
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = categoryIconFor(cat.iconKey),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(cat.name) }
                            )
                        }
                    }
                }
            }

            // Date Stepper (BS + AD simultaneously shown for clarity)
            LedgerCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = {
                        haptics.tap()
                        timestamp -= 86_400_000L
                    }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous day")
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = BsDateConverter.formatDate(timestamp, uiState.preferences.calendarMode),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        val altMode = if (uiState.preferences.calendarMode == com.mohar.app.util.bsdate.CalendarMode.BS) {
                            com.mohar.app.util.bsdate.CalendarMode.AD
                        } else {
                            com.mohar.app.util.bsdate.CalendarMode.BS
                        }
                        Text(
                            text = "${BsDateConverter.formatDate(timestamp, altMode)} · ${BsDateConverter.formatTime12(timestamp)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MoharTheme.colors.textSecondary
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            haptics.tap()
                            timestamp = System.currentTimeMillis()
                        }) {
                            Text("Today", style = MaterialTheme.typography.labelMedium)
                        }
                        IconButton(onClick = {
                            haptics.tap()
                            timestamp += 86_400_000L
                        }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next day")
                        }
                    }
                }
            }

            // Optional Details
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = paymentMethod,
                    onValueChange = { paymentMethod = it },
                    label = { Text("Method") },
                    placeholder = { Text("Cash / Fonepay") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text("Tags") },
                    placeholder = { Text("dashain, office") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Note / PAN / Reference") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 3
            )

            // Scanned Receipt Thumbnail Preview (decoded asynchronously on Dispatchers.IO with downsampling)
            receiptPath?.let { path ->
                val bmp by produceState<android.graphics.Bitmap?>(initialValue = null, path) {
                    value = withContext(Dispatchers.IO) {
                        val f = File(path)
                        if (!f.exists()) return@withContext null
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(path, bounds)
                        var sample = 1
                        while (bounds.outWidth / sample > 960 || bounds.outHeight / sample > 640) {
                            sample *= 2
                        }
                        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                        BitmapFactory.decodeFile(path, opts)
                    }
                }
                if (bmp != null) {
                    LedgerCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "Attached Receipt",
                                style = MaterialTheme.typography.labelSmall,
                                color = MoharTheme.colors.textSecondary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Image(
                                bitmap = bmp!!.asImageBitmap(),
                                contentDescription = "Receipt thumbnail",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        }
                    }
                }
            }

            // Save Button
            Button(
                onClick = {
                    if (parsedAmountPaisa <= 0L) return@Button
                    haptics.confirm()
                    val entity = TransactionEntity(
                        id = existingTx?.id ?: UUID.randomUUID().toString(),
                        timestamp = timestamp,
                        type = type,
                        amountPaisa = parsedAmountPaisa,
                        accountId = accountId,
                        toAccountId = if (type == TransactionType.TRANSFER) toAccountId else null,
                        categoryId = if (type == TransactionType.TRANSFER) null else categoryId,
                        counterparty = counterparty.trim(),
                        paymentMethod = paymentMethod.trim(),
                        tags = tags.trim(),
                        note = note.trim(),
                        source = source,
                        status = TransactionStatus.APPROVED,
                        referenceId = referenceId,
                        rawText = rawText,
                        receiptImagePath = receiptPath
                    )
                    onSave(entity)
                },
                enabled = parsedAmountPaisa > 0L,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = activeAccent),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                Icon(Icons.Default.Check, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (existingTx?.status == TransactionStatus.PENDING) "Approve & Save" else "Save Entry",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
