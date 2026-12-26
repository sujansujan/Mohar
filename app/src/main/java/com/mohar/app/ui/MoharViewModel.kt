package com.mohar.app.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mohar.app.data.db.AccountEntity
import com.mohar.app.data.db.AccountType
import com.mohar.app.data.db.BudgetEntity
import com.mohar.app.data.db.CategoryEntity
import com.mohar.app.data.db.CategoryType
import com.mohar.app.data.db.CustomParserRuleEntity
import com.mohar.app.data.db.DefaultSeedData
import com.mohar.app.data.db.RecurringBillEntity
import com.mohar.app.data.db.SapatiEntity
import com.mohar.app.data.db.SapatiType
import com.mohar.app.data.db.TransactionEntity
import com.mohar.app.data.db.TransactionSource
import com.mohar.app.data.db.TransactionStatus
import com.mohar.app.data.db.TransactionType
import com.mohar.app.data.export.StatementImportPreview
import com.mohar.app.data.export.StatementRow
import com.mohar.app.data.export.WatchFolderStatementFile
import com.mohar.app.data.ocr.MlKitReceiptScanner
import com.mohar.app.data.ocr.ParsedReceipt
import com.mohar.app.data.prefs.UserPreferences
import com.mohar.app.data.repository.AccountWithBalance
import com.mohar.app.data.repository.MoharRepository
import com.mohar.app.ui.theme.ThemePreference
import com.mohar.app.util.CurrencyFormatter
import com.mohar.app.util.bsdate.ActiveMonthPeriod
import com.mohar.app.util.bsdate.BsDateConverter
import com.mohar.app.util.bsdate.CalendarMode
import com.mohar.app.util.bsdate.SmsImportScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CategorySpendItem(
    val category: CategoryEntity,
    val spentPaisa: Long,
    val percentage: Float
)

data class BudgetProgressItem(
    val budgetId: String?,
    val category: CategoryEntity?, // null = Overall
    val limitPaisa: Long,
    val spentPaisa: Long
) {
    val ratio: Float
        get() = if (limitPaisa <= 0L) 0f else (spentPaisa.toFloat() / limitPaisa.toFloat())
    val percentInt: Int
        get() = if (limitPaisa <= 0L) 0 else ((spentPaisa * 100L) / limitPaisa).toInt()
}

data class SapatiSummary(
    val totalLentOutstandingPaisa: Long = 0L,
    val totalBorrowedOutstandingPaisa: Long = 0L,
    val activeCount: Int = 0
)

data class BalanceDriftAlert(
    val accountId: String,
    val accountName: String,
    val bookBalancePaisa: Long,
    val reportedBalancePaisa: Long,
    val driftPaisa: Long, // reported - book (negative means ledger is higher than bank -> missed expense)
    val reportedAt: Long
)

data class OcrDraft(
    val parsed: ParsedReceipt,
    val thumbnailPath: String?
)

data class MoharUiState(
    val preferences: UserPreferences = UserPreferences(),
    val activePeriod: ActiveMonthPeriod = BsDateConverter.currentPeriod(CalendarMode.BS),
    val accountsWithBalance: List<AccountWithBalance> = emptyList(),
    val balanceDriftAlerts: List<BalanceDriftAlert> = emptyList(),
    val netBalancePaisa: Long = 0L,
    val categories: List<CategoryEntity> = emptyList(),
    val monthTransactions: List<TransactionEntity> = emptyList(),
    val monthIncomePaisa: Long = 0L,
    val monthExpensePaisa: Long = 0L,
    val pendingTransactions: List<TransactionEntity> = emptyList(),
    val overallBudget: BudgetProgressItem? = null,
    val categoryBudgets: List<BudgetProgressItem> = emptyList(),
    val categoryBreakdown: List<CategorySpendItem> = emptyList(),
    val sapatiRecords: List<SapatiEntity> = emptyList(),
    val sapatiSummary: SapatiSummary = SapatiSummary(),
    val recurringBills: List<RecurringBillEntity> = emptyList(),
    val customParserRules: List<CustomParserRuleEntity> = emptyList(),
    val isScanningOcr: Boolean = false
)

class MoharViewModel(
    private val repository: MoharRepository,
    private val receiptScanner: MlKitReceiptScanner
) : ViewModel() {

    private val activePeriodFlow = MutableStateFlow(BsDateConverter.currentPeriod(CalendarMode.BS))
    private val isScanningOcrFlow = MutableStateFlow(false)

    private val _pendingOcrDraft = MutableStateFlow<OcrDraft?>(null)
    val pendingOcrDraft: StateFlow<OcrDraft?> = _pendingOcrDraft

    private val _statementPreview = MutableStateFlow<StatementImportPreview?>(null)
    val statementPreview: StateFlow<StatementImportPreview?> = _statementPreview

    private val _isParsingStatement = MutableStateFlow(false)
    val isParsingStatement: StateFlow<Boolean> = _isParsingStatement

    private val _watchFolderFiles = MutableStateFlow<List<WatchFolderStatementFile>>(emptyList())
    val watchFolderFiles: StateFlow<List<WatchFolderStatementFile>> = _watchFolderFiles

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
            val prefs = repository.preferences.preferencesFlow.first()
            activePeriodFlow.value = BsDateConverter.currentPeriod(prefs.calendarMode)
        }
    }

    private data class CoreSlice(
        val prefs: UserPreferences,
        val period: ActiveMonthPeriod,
        val accounts: List<AccountWithBalance>,
        val categories: List<CategoryEntity>,
        val approvedTx: List<TransactionEntity>
    )

    private data class SecondarySlice(
        val pendingTx: List<TransactionEntity>,
        val budgets: List<BudgetEntity>,
        val sapati: List<SapatiEntity>,
        val bills: List<RecurringBillEntity>,
        val rules: List<CustomParserRuleEntity>
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val activeMonthTransactionsFlow = activePeriodFlow.flatMapLatest { period ->
        repository.observeApprovedInPeriod(period)
    }

    private val coreSliceFlow = combine(
        repository.preferences.preferencesFlow,
        activePeriodFlow,
        repository.accountsWithBalanceFlow,
        repository.categoriesFlow,
        activeMonthTransactionsFlow
    ) { prefs, period, accounts, categories, monthTx ->
        CoreSlice(prefs, period, accounts, categories, monthTx)
    }

    private val secondarySliceFlow = combine(
        repository.pendingTransactionsFlow,
        repository.budgetsFlow,
        repository.sapatiRecordsFlow,
        repository.recurringBillsFlow,
        repository.customParserRulesFlow
    ) { pending, budgets, sapati, bills, rules ->
        SecondarySlice(pending, budgets, sapati, bills, rules)
    }

    val uiState: StateFlow<MoharUiState> = combine(
        coreSliceFlow,
        secondarySliceFlow,
        isScanningOcrFlow
    ) { core, sec, scanning ->
        val monthTx = core.approvedTx

        var incomeSum = 0L
        var expenseSum = 0L
        val spendByCategory = HashMap<String, Long>()
        for (tx in monthTx) {
            when (tx.type) {
                TransactionType.INCOME -> incomeSum += tx.amountPaisa
                TransactionType.EXPENSE -> {
                    expenseSum += tx.amountPaisa
                    val cid = tx.categoryId ?: DefaultSeedData.CAT_OTHER_EXPENSE_ID
                    spendByCategory[cid] = (spendByCategory[cid] ?: 0L) + tx.amountPaisa
                }
                TransactionType.TRANSFER -> Unit
            }
        }

        val categoryMap = core.categories.associateBy { it.id }
        val breakdown = spendByCategory.entries
            .sortedByDescending { it.value }
            .mapNotNull { (cid, spent) ->
                val cat = categoryMap[cid] ?: return@mapNotNull null
                val pct = if (expenseSum > 0L) (spent.toFloat() / expenseSum.toFloat()) else 0f
                CategorySpendItem(category = cat, spentPaisa = spent, percentage = pct)
            }

        // Resolve effective budgets for active period (period-specific overrides DEFAULT)
        val relevantBudgets = sec.budgets.filter {
            it.periodKey == core.period.budgetPeriodKey || it.periodKey == "DEFAULT"
        }
        val effectiveByCat = relevantBudgets
            .groupBy { it.categoryId }
            .mapValues { (_, list) ->
                list.firstOrNull { it.periodKey == core.period.budgetPeriodKey } ?: list.first()
            }

        val overallBudgetEntity = effectiveByCat[null]
        val overallProgress = overallBudgetEntity?.let {
            BudgetProgressItem(
                budgetId = it.id,
                category = null,
                limitPaisa = it.limitPaisa,
                spentPaisa = expenseSum
            )
        }

        val expenseCategories = core.categories.filter { it.type == CategoryType.EXPENSE }
        val categoryBudgetItems = expenseCategories.map { cat ->
            val b = effectiveByCat[cat.id]
            BudgetProgressItem(
                budgetId = b?.id,
                category = cat,
                limitPaisa = b?.limitPaisa ?: 0L,
                spentPaisa = spendByCategory[cat.id] ?: 0L
            )
        }.sortedWith(
            compareByDescending<BudgetProgressItem> { it.limitPaisa > 0L }
                .thenByDescending { it.spentPaisa }
                .thenBy { it.category?.sortOrder ?: 999 }
        )

        val activeSapati = sec.sapati.filterNot { it.isSettled }
        val sapatiSummary = SapatiSummary(
            totalLentOutstandingPaisa = activeSapati
                .filter { it.type == SapatiType.LENT }
                .sumOf { it.remainingPaisa },
            totalBorrowedOutstandingPaisa = activeSapati
                .filter { it.type == SapatiType.BORROWED }
                .sumOf { it.remainingPaisa },
            activeCount = activeSapati.size
        )

        val now = System.currentTimeMillis()
        val driftWindowMs = 7L * 86_400_000L
        val pendingAccountIds = sec.pendingTx.flatMap { listOfNotNull(it.accountId, it.toAccountId) }.toSet()
        val driftAlerts = core.accounts.mapNotNull { item ->
            val reported = item.account.lastReportedBalancePaisa ?: return@mapNotNull null
            if (now - item.account.lastReportedBalanceAt > driftWindowMs) return@mapNotNull null
            if (item.account.id in pendingAccountIds) return@mapNotNull null
            val drift = reported - item.balancePaisa
            if (kotlin.math.abs(drift) < 100L) return@mapNotNull null
            BalanceDriftAlert(
                accountId = item.account.id,
                accountName = item.account.name,
                bookBalancePaisa = item.balancePaisa,
                reportedBalancePaisa = reported,
                driftPaisa = drift,
                reportedAt = item.account.lastReportedBalanceAt
            )
        }

        MoharUiState(
            preferences = core.prefs,
            activePeriod = core.period,
            accountsWithBalance = core.accounts,
            balanceDriftAlerts = driftAlerts,
            netBalancePaisa = core.accounts.sumOf { it.balancePaisa },
            categories = core.categories,
            monthTransactions = monthTx,
            monthIncomePaisa = incomeSum,
            monthExpensePaisa = expenseSum,
            pendingTransactions = sec.pendingTx,
            overallBudget = overallProgress,
            categoryBudgets = categoryBudgetItems,
            categoryBreakdown = breakdown,
            sapatiRecords = sec.sapati,
            sapatiSummary = sapatiSummary,
            recurringBills = sec.bills,
            customParserRules = sec.rules,
            isScanningOcr = scanning
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = MoharUiState()
        )

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun previousPeriod() {
        activePeriodFlow.value = activePeriodFlow.value.previous()
    }

    fun nextPeriod() {
        activePeriodFlow.value = activePeriodFlow.value.next()
    }

    fun toggleCalendarMode() {
        val current = activePeriodFlow.value.calendarMode
        val next = if (current == CalendarMode.BS) CalendarMode.AD else CalendarMode.BS
        setCalendarMode(next)
    }

    fun setCalendarMode(mode: CalendarMode) {
        activePeriodFlow.value = activePeriodFlow.value.switchMode(mode)
        viewModelScope.launch {
            repository.preferences.setCalendarMode(mode)
        }
    }

    fun setThemePreference(pref: ThemePreference) {
        viewModelScope.launch { repository.preferences.setThemePreference(pref) }
    }

    fun setAutoApproveKnownMerchants(enabled: Boolean) {
        viewModelScope.launch { repository.preferences.setAutoApproveKnownMerchants(enabled) }
    }

    fun setSmsCaptureEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.preferences.setSmsCaptureEnabled(enabled) }
    }

    fun setStatementFolderUri(uriString: String?) {
        viewModelScope.launch {
            repository.preferences.setStatementFolderUri(uriString)
            refreshWatchFolderStatements(uriString)
            if (uriString != null) showMessage("Statement watch folder linked.")
        }
    }

    fun refreshWatchFolderStatements(uriOverride: String? = null) {
        viewModelScope.launch {
            val uri = uriOverride ?: uiState.value.preferences.statementFolderUri
            _watchFolderFiles.value = if (!uri.isNullOrBlank()) {
                repository.listWatchFolderStatements(uri)
            } else {
                emptyList()
            }
        }
    }

    fun setWeeklyCheckInEnabled(context: android.content.Context, enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.setWeeklyCheckInEnabled(enabled)
            com.mohar.app.service.WeeklyCheckInWorker.setEnabled(context, enabled)
            showMessage(if (enabled) "Weekly check-in reminder enabled." else "Weekly check-in reminder off.")
        }
    }

    fun alignAccountToClosingBalance(accountId: String, accountName: String, targetClosingPaisa: Long) {
        viewModelScope.launch {
            val delta = repository.alignAccountOpeningBalance(accountId, targetClosingPaisa)
            if (delta == 0L) {
                showMessage("$accountName already matches closing balance.")
            } else {
                showMessage("Aligned $accountName opening balance to match ${CurrencyFormatter.formatPaisa(targetClosingPaisa)}.")
            }
        }
    }

    fun dismissBalanceDrift(accountId: String) {
        viewModelScope.launch {
            repository.dismissBalanceDrift(accountId)
        }
    }

    fun scanSmsInbox(calendarMode: CalendarMode, scope: SmsImportScope) {
        viewModelScope.launch {
            val fromLabel = BsDateConverter.describeImportStart(calendarMode, scope)
            val res = repository.scanSmsInboxForPeriod(calendarMode, scope)
            res.onSuccess { count ->
                showMessage(
                    if (count > 0) "Imported $count SMS alerts since $fromLabel."
                    else "No bank/wallet SMS found since $fromLabel."
                )
            }.onFailure { err ->
                showMessage("SMS import failed: ${err.localizedMessage ?: "Grant SMS permission first"}")
            }
        }
    }

    fun approveAllPending() {
        viewModelScope.launch {
            val count = repository.approveAllPendingTransactions()
            if (count > 0) {
                showMessage("Approved $count transactions into ledger.")
            }
        }
    }

    fun setSyncFolderUri(uriString: String?) {
        viewModelScope.launch {
            repository.preferences.setSyncFolderUri(uriString)
            if (uriString != null) {
                showMessage("Sync folder configured.")
            }
        }
    }

    fun setAutoSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.setAutoSyncEnabled(enabled)
            if (enabled) {
                exportNow()
            }
        }
    }

    // --- Transactions ---
    suspend fun getTransactionById(id: String): TransactionEntity? = repository.getTransactionById(id)

    suspend fun lookupCategoryForMerchant(counterparty: String): String? =
        repository.lookupCategoryForMerchant(counterparty)

    fun saveTransaction(tx: TransactionEntity, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.saveTransaction(tx, learnMerchantCategory = true)
            onDone()
        }
    }

    fun deleteTransaction(id: String) {
        viewModelScope.launch {
            repository.deleteTransaction(id)
            showMessage("Transaction deleted.")
        }
    }

    fun approvePending(
        tx: TransactionEntity,
        categoryId: String? = tx.categoryId,
        type: TransactionType = tx.type
    ) {
        viewModelScope.launch {
            repository.approvePendingTransaction(
                txId = tx.id,
                categoryId = categoryId,
                type = type
            )
            showMessage("Transaction approved.")
        }
    }

    fun dismissPending(txId: String) {
        viewModelScope.launch {
            repository.deleteTransaction(txId)
            showMessage("Dismissed from review queue.")
        }
    }

    // --- Accounts & Reconcile Cash ---
    fun saveAccount(
        id: String?,
        name: String,
        type: AccountType,
        bankName: String,
        last4Digits: String,
        openingBalancePaisa: Long
    ) {
        viewModelScope.launch {
            val entity = if (id != null) {
                val existing = uiState.value.accountsWithBalance.firstOrNull { it.account.id == id }?.account
                (existing ?: AccountEntity(id = id, name = name, type = type)).copy(
                    name = name.trim(),
                    type = type,
                    bankName = bankName.trim(),
                    last4Digits = last4Digits.filter(Char::isDigit).takeLast(4),
                    openingBalancePaisa = openingBalancePaisa
                )
            } else {
                AccountEntity(
                    name = name.trim(),
                    type = type,
                    bankName = bankName.trim(),
                    last4Digits = last4Digits.filter(Char::isDigit).takeLast(4),
                    openingBalancePaisa = openingBalancePaisa,
                    sortOrder = uiState.value.accountsWithBalance.size
                )
            }
            repository.saveAccount(entity)
            showMessage("Account saved.")
        }
    }

    fun archiveAccount(id: String) {
        viewModelScope.launch {
            repository.archiveAccount(id)
            showMessage("Account archived.")
        }
    }

    fun reconcileCash(actualCashPaisa: Long) {
        viewModelScope.launch {
            val diff = repository.reconcileCash(actualCashPaisa)
            if (diff == 0L) {
                showMessage("Cash balance already matches.")
            } else {
                val label = if (diff < 0L) "Logged Uncategorized Cash expense" else "Logged Cash surplus"
                showMessage("$label (${CurrencyFormatter.formatPaisa(kotlin.math.abs(diff))}).")
            }
        }
    }

    fun reconcileAccount(accountId: String, accountName: String, actualBalancePaisa: Long) {
        viewModelScope.launch {
            val diff = repository.reconcileAccount(accountId, actualBalancePaisa)
            if (diff == 0L) {
                showMessage("$accountName balance already matches.")
            } else {
                val dir = if (diff < 0L) "adjustment expense" else "adjustment income"
                showMessage("Reconciled $accountName (${CurrencyFormatter.formatPaisa(kotlin.math.abs(diff))} $dir).")
            }
        }
    }

    fun previewBankStatement(uri: Uri, fileName: String, accountId: String) {
        viewModelScope.launch {
            _isParsingStatement.value = true
            val res = repository.previewBankStatement(uri, fileName, accountId)
            _isParsingStatement.value = false
            res.onSuccess { preview ->
                _statementPreview.value = preview
                if (preview.totalParsed == 0) {
                    showMessage("No transaction rows detected in this file.")
                }
            }.onFailure { err ->
                showMessage("Could not read statement: ${err.localizedMessage ?: "Unsupported file"}")
            }
        }
    }

    fun clearStatementPreview() {
        _statementPreview.value = null
    }

    fun commitStatementImport(rows: List<StatementRow>, accountId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val count = repository.commitStatementImport(rows, accountId)
            _statementPreview.value = null
            showMessage("Imported $count missed transactions into Review Inbox.")
            onDone()
        }
    }

    // --- Budgets ---
    fun saveBudget(categoryId: String?, limitPaisa: Long, applyToAllMonths: Boolean = true) {
        viewModelScope.launch {
            val key = if (applyToAllMonths) "DEFAULT" else activePeriodFlow.value.budgetPeriodKey
            repository.saveBudget(key, categoryId, limitPaisa)
            showMessage("Budget saved.")
        }
    }

    fun deleteBudget(budgetId: String) {
        viewModelScope.launch {
            repository.deleteBudget(budgetId)
            showMessage("Budget removed.")
        }
    }

    // --- Sapati (Udharo) ---
    fun saveSapati(
        personName: String,
        type: SapatiType,
        amountPaisa: Long,
        accountId: String,
        note: String
    ) {
        viewModelScope.launch {
            repository.saveSapati(
                SapatiEntity(
                    personName = personName.trim(),
                    type = type,
                    totalAmountPaisa = amountPaisa,
                    accountId = accountId,
                    note = note.trim()
                )
            )
            showMessage("Sapati entry saved.")
        }
    }

    fun recordSapatiRepayment(sapatiId: String, amountPaisa: Long, accountId: String, note: String) {
        viewModelScope.launch {
            repository.recordSapatiRepayment(sapatiId, amountPaisa, accountId, note.trim())
            showMessage("Repayment recorded.")
        }
    }

    fun deleteSapati(id: String) {
        viewModelScope.launch {
            repository.deleteSapati(id)
            showMessage("Sapati entry deleted.")
        }
    }

    // --- Categories ---
    fun saveCategory(name: String, type: CategoryType, iconKey: String) {
        viewModelScope.launch {
            repository.saveCategory(
                CategoryEntity(
                    name = name.trim(),
                    type = type,
                    iconKey = iconKey,
                    isDefault = false,
                    sortOrder = uiState.value.categories.size
                )
            )
            showMessage("Category added.")
        }
    }

    fun deleteCategory(cat: CategoryEntity) {
        viewModelScope.launch {
            repository.deleteCategory(cat)
            showMessage("Category removed.")
        }
    }

    // --- Recurring Bills ---
    fun saveRecurringBill(bill: RecurringBillEntity) {
        viewModelScope.launch {
            repository.saveRecurringBill(bill)
            showMessage("Recurring bill saved.")
        }
    }

    fun deleteRecurringBill(id: String) {
        viewModelScope.launch {
            repository.deleteRecurringBill(id)
            showMessage("Recurring bill deleted.")
        }
    }

    fun markBillPaid(bill: RecurringBillEntity) {
        viewModelScope.launch {
            val periodKey = BsDateConverter.currentPeriod(bill.calendarMode).budgetPeriodKey
            repository.markRecurringBillPaid(bill, periodKey)
            showMessage("Marked '${bill.title}' paid and logged expense.")
        }
    }

    // --- Custom Parser Rules ---
    fun saveCustomParserRule(rule: CustomParserRuleEntity) {
        viewModelScope.launch {
            repository.saveCustomParserRule(rule)
            showMessage("Custom parser rule saved.")
        }
    }

    fun deleteCustomParserRule(id: String) {
        viewModelScope.launch {
            repository.deleteCustomParserRule(id)
            showMessage("Custom parser rule deleted.")
        }
    }

    fun testIngestSampleToInbox(sender: String, body: String) {
        viewModelScope.launch {
            val tx = repository.ingestCapturedMessage(
                sender = sender,
                body = body,
                source = TransactionSource.SMS
            )
            if (tx != null) {
                showMessage("Captured into ${if (tx.status == TransactionStatus.PENDING) "Review Inbox" else "Ledger"}!")
            } else {
                showMessage("Message did not match any parser rule.")
            }
        }
    }

    // --- OCR / Bill Scanner & Share Intent ---
    fun scanImageUri(uri: Uri, onResultReady: () -> Unit = {}) {
        viewModelScope.launch {
            isScanningOcrFlow.value = true
            try {
                val res = receiptScanner.scanUri(uri, saveThumbnail = true)
                _pendingOcrDraft.value = OcrDraft(res.parsedReceipt, res.thumbnailPath)
                onResultReady()
            } catch (e: Exception) {
                showMessage("Could not scan receipt: ${e.localizedMessage ?: "Unknown error"}")
            } finally {
                isScanningOcrFlow.value = false
            }
        }
    }

    fun setOcrDraft(draft: OcrDraft) {
        _pendingOcrDraft.value = draft
    }

    fun consumeOcrDraft(): OcrDraft? {
        val current = _pendingOcrDraft.value
        _pendingOcrDraft.value = null
        return current
    }

    // --- Export & Import ---
    fun exportNow() {
        viewModelScope.launch {
            val res = repository.exportToConfiguredFolder()
            res.onSuccess { count ->
                showMessage("Exported $count transactions (CSV + JSONL).")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "Select a sync folder first.")
            }
        }
    }

    fun importFromUri(uri: Uri, nameHint: String = "") {
        viewModelScope.launch {
            val res = repository.importFromFileUri(uri, nameHint)
            res.onSuccess { summary ->
                showMessage("Imported ${summary.importedCount} new (${summary.skippedDuplicates} duplicates skipped).")
            }.onFailure { err ->
                showMessage("Import failed: ${err.localizedMessage ?: "Invalid file"}")
            }
        }
    }

    fun importFromSyncFolder() {
        viewModelScope.launch {
            val res = repository.importFromSyncFolder()
            res.onSuccess { summary ->
                showMessage("Imported ${summary.importedCount} new (${summary.skippedDuplicates} duplicates skipped).")
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "Import failed.")
            }
        }
    }

    class Factory(
        private val repository: MoharRepository,
        private val receiptScanner: MlKitReceiptScanner
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MoharViewModel(repository, receiptScanner) as T
        }
    }
}
