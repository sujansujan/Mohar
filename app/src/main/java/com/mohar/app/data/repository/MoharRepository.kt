package com.mohar.app.data.repository

import android.content.Context
import android.net.Uri
import android.provider.Telephony
import androidx.room.withTransaction
import com.mohar.app.data.db.AccountEntity
import com.mohar.app.data.db.AccountType
import com.mohar.app.data.db.BudgetEntity
import com.mohar.app.data.db.CategoryEntity
import com.mohar.app.data.db.CategoryType
import com.mohar.app.data.db.CustomParserRuleEntity
import com.mohar.app.data.db.DefaultSeedData
import com.mohar.app.data.db.MerchantCategoryRuleEntity
import com.mohar.app.data.db.MoharDatabase
import com.mohar.app.data.db.RecurringBillEntity
import com.mohar.app.data.db.SapatiEntity
import com.mohar.app.data.db.SapatiRepaymentEntity
import com.mohar.app.data.db.SapatiType
import com.mohar.app.data.db.TransactionEntity
import com.mohar.app.data.db.TransactionSource
import com.mohar.app.data.db.TransactionStatus
import com.mohar.app.data.db.TransactionType
import com.mohar.app.data.export.BankStatementFileReader
import com.mohar.app.data.export.BankStatementParser
import com.mohar.app.data.export.ImportSummary
import com.mohar.app.data.export.LedgerExportImport
import com.mohar.app.data.export.SafFolderSyncManager
import com.mohar.app.data.export.StatementImportPreview
import com.mohar.app.data.export.StatementRow
import com.mohar.app.data.export.WatchFolderStatementFile
import com.mohar.app.data.parser.NepalParserRegistry
import com.mohar.app.data.parser.ParsedTransaction
import com.mohar.app.data.parser.TransactionDeduplicator
import com.mohar.app.data.prefs.UserPreferences
import com.mohar.app.data.prefs.UserPreferencesRepository
import com.mohar.app.service.MoharNotificationHelper
import com.mohar.app.util.CurrencyFormatter
import com.mohar.app.util.bsdate.ActiveMonthPeriod
import com.mohar.app.util.bsdate.BsDateConverter
import com.mohar.app.util.bsdate.CalendarMode
import com.mohar.app.util.bsdate.SmsImportScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

data class AccountWithBalance(
    val account: AccountEntity,
    val balancePaisa: Long
)

class MoharRepository(
    private val context: Context,
    private val db: MoharDatabase,
    val preferences: UserPreferencesRepository,
    val safSyncManager: SafFolderSyncManager,
    private val statementReader: BankStatementFileReader = BankStatementFileReader(context)
) {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val seeded = AtomicBoolean(false)
    private val seedMutex = Mutex()
    private val syncMutex = Mutex()
    @Volatile private var pendingSyncJob: Job? = null

    private val accountDao = db.accountDao()
    private val categoryDao = db.categoryDao()
    private val transactionDao = db.transactionDao()
    private val budgetDao = db.budgetDao()
    private val sapatiDao = db.sapatiDao()
    private val recurringBillDao = db.recurringBillDao()
    private val merchantRuleDao = db.merchantCategoryRuleDao()
    private val customParserRuleDao = db.customParserRuleDao()

    val accountsFlow: Flow<List<AccountEntity>> = accountDao.observeActiveAccounts()
    val categoriesFlow: Flow<List<CategoryEntity>> = categoryDao.observeAllCategories()
    val allTransactionsFlow: Flow<List<TransactionEntity>> = transactionDao.observeAll()
    val approvedTransactionsFlow: Flow<List<TransactionEntity>> = transactionDao.observeApproved()
    val pendingTransactionsFlow: Flow<List<TransactionEntity>> = transactionDao.observePending()
    val budgetsFlow: Flow<List<BudgetEntity>> = budgetDao.observeAllBudgets()
    val sapatiRecordsFlow: Flow<List<SapatiEntity>> = sapatiDao.observeAll()
    val sapatiRepaymentsFlow: Flow<List<SapatiRepaymentEntity>> = sapatiDao.observeAllRepayments()
    val recurringBillsFlow: Flow<List<RecurringBillEntity>> = recurringBillDao.observeAll()
    val customParserRulesFlow: Flow<List<CustomParserRuleEntity>> = customParserRuleDao.observeAll()
    val merchantRulesFlow: Flow<List<MerchantCategoryRuleEntity>> = merchantRuleDao.observeAll()

    /**
     * Live computed account balances pushed down into SQLite (O(accounts) rows in memory instead of
     * deserializing lifetime TransactionEntity rows on every DB write).
     */
    val accountsWithBalanceFlow: Flow<List<AccountWithBalance>> = combine(
        accountsFlow,
        transactionDao.observeApprovedAccountDeltas()
    ) { accounts, deltas ->
        val deltaMap = deltas.associate { it.accId to it.netDeltaPaisa }
        accounts.map { acc ->
            AccountWithBalance(
                account = acc,
                balancePaisa = acc.openingBalancePaisa + (deltaMap[acc.id] ?: 0L)
            )
        }
    }

    suspend fun ensureSeeded() {
        if (seeded.get()) return
        seedMutex.withLock {
            if (seeded.get()) return
            db.withTransaction {
                if (accountDao.count() == 0) {
                    accountDao.insertAllIgnore(DefaultSeedData.defaultAccounts())
                } else {
                    accountDao.getById(DefaultSeedData.ACCOUNT_KHALTI_ID)?.let { khalti ->
                        if (khalti.name == "Khalti (by IME)") {
                            accountDao.upsert(khalti.copy(name = "Khalti"))
                        }
                    }
                }
                if (categoryDao.count() == 0) {
                    categoryDao.insertAllIgnore(DefaultSeedData.defaultCategories())
                }
            }
            seeded.set(true)
        }
    }

    fun observeApprovedInPeriod(period: ActiveMonthPeriod): Flow<List<TransactionEntity>> {
        val (start, end) = period.toEpochRange()
        return transactionDao.observeApprovedInRange(start, end)
    }

    suspend fun getTransactionById(id: String): TransactionEntity? = transactionDao.getById(id)

    suspend fun saveTransaction(
        tx: TransactionEntity,
        learnMerchantCategory: Boolean = true
    ) {
        val normalized = tx.copy(updatedAt = System.currentTimeMillis())
        transactionDao.upsert(normalized)

        if (learnMerchantCategory &&
            normalized.type != TransactionType.TRANSFER &&
            normalized.counterparty.isNotBlank() &&
            !normalized.categoryId.isNullOrBlank()
        ) {
            saveMerchantCategoryRule(normalized.counterparty, normalized.categoryId)
        }

        if (normalized.status == TransactionStatus.APPROVED && normalized.type == TransactionType.EXPENSE) {
            checkBudgetThresholds(normalized)
        }
        triggerAutoSyncIfEnabled()
    }

    suspend fun approvePendingTransaction(
        txId: String,
        categoryId: String?,
        accountId: String? = null,
        toAccountId: String? = null,
        type: TransactionType? = null,
        counterparty: String? = null
    ) {
        val existing = transactionDao.getById(txId) ?: return
        val updated = existing.copy(
            status = TransactionStatus.APPROVED,
            categoryId = if ((type ?: existing.type) == TransactionType.TRANSFER) null else (categoryId ?: existing.categoryId),
            accountId = accountId ?: existing.accountId,
            toAccountId = toAccountId ?: existing.toAccountId,
            type = type ?: existing.type,
            counterparty = counterparty ?: existing.counterparty,
            updatedAt = System.currentTimeMillis()
        )
        saveTransaction(updated, learnMerchantCategory = true)
    }

    suspend fun approveAllPendingTransactions(): Int {
        val count = transactionDao.approveAllPendingBulk(System.currentTimeMillis())
        if (count > 0) triggerAutoSyncIfEnabled()
        return count
    }

    suspend fun deleteTransaction(id: String) {
        transactionDao.deleteById(id)
        triggerAutoSyncIfEnabled()
    }

    suspend fun saveAccount(account: AccountEntity) {
        accountDao.upsert(account)
    }

    suspend fun archiveAccount(accountId: String) {
        accountDao.archive(accountId)
    }

    /**
     * 1-tap Reconcile Cash: adjusts physical Cash wallet balance to match actual counted cash,
     * logging the difference as an APPROVED transaction under "Uncategorized Cash".
     */
    suspend fun reconcileCash(actualCashPaisa: Long): Long {
        val accounts = accountDao.getAllAccountsOnce()
        val cashAccount = accounts.firstOrNull { it.type == AccountType.CASH && !it.isArchived }
            ?: accounts.firstOrNull { it.id == DefaultSeedData.ACCOUNT_CASH_ID }
            ?: return 0L
        return reconcileAccount(cashAccount.id, actualCashPaisa)
    }

    /**
     * Reconciles ANY account (Cash, Bank, or Wallet) against its true balance, logging any
     * discrepancy (e.g., from missed bank SMS) so balances stay accurate.
     */
    suspend fun reconcileAccount(accountId: String, actualBalancePaisa: Long): Long {
        val account = accountDao.getById(accountId) ?: return 0L
        val currentBalance = account.openingBalancePaisa + transactionDao.getApprovedDeltaForAccountOnce(account.id)

        val diff = actualBalancePaisa - currentBalance
        if (diff == 0L) return 0L

        val isCash = account.type == AccountType.CASH
        val categoryId = when {
            diff < 0L && isCash -> DefaultSeedData.CAT_UNCATEGORIZED_CASH_ID
            diff < 0L -> DefaultSeedData.CAT_OTHER_EXPENSE_ID
            else -> DefaultSeedData.CAT_OTHER_INCOME_ID
        }
        val tx = TransactionEntity(
            type = if (diff < 0L) TransactionType.EXPENSE else TransactionType.INCOME,
            amountPaisa = abs(diff),
            accountId = account.id,
            categoryId = categoryId,
            counterparty = if (isCash) "Cash Reconciliation" else "${account.name} Reconciliation",
            paymentMethod = account.name,
            note = if (isCash) {
                "Adjusted cash from ${CurrencyFormatter.formatPaisa(currentBalance)} to ${CurrencyFormatter.formatPaisa(actualBalancePaisa)}"
            } else {
                "Balance sync (missed SMS/entry): ${CurrencyFormatter.formatPaisa(currentBalance)} → ${CurrencyFormatter.formatPaisa(actualBalancePaisa)}"
            },
            source = TransactionSource.RECONCILE,
            status = TransactionStatus.APPROVED
        )
        saveTransaction(tx, learnMerchantCategory = false)
        accountDao.updateReportedBalance(account.id, null, 0L)
        return diff
    }

    /**
     * Aligns an account's opening balance so its live computed balance matches an authoritative
     * Bank Statement Closing Balance without inserting a fake expense or income entry.
     */
    suspend fun alignAccountOpeningBalance(accountId: String, targetBalancePaisa: Long): Long {
        val account = accountDao.getById(accountId) ?: return 0L
        val currentBalance = account.openingBalancePaisa + transactionDao.getApprovedDeltaForAccountOnce(account.id)
        val delta = targetBalancePaisa - currentBalance
        if (delta != 0L) {
            accountDao.upsert(
                account.copy(
                    openingBalancePaisa = account.openingBalancePaisa + delta,
                    lastReportedBalancePaisa = null,
                    lastReportedBalanceAt = 0L
                )
            )
        } else {
            accountDao.updateReportedBalance(account.id, null, 0L)
        }
        return delta
    }

    suspend fun dismissBalanceDrift(accountId: String) {
        accountDao.updateReportedBalance(accountId, null, 0L)
    }

    fun listWatchFolderStatements(treeUriString: String): List<WatchFolderStatementFile> =
        statementReader.listRecentStatementsInFolder(treeUriString)

    suspend fun previewBankStatement(
        uri: Uri,
        fileName: String,
        accountId: String
    ): Result<StatementImportPreview> {
        val parseResult = statementReader.parseStatementUri(uri, fileName).getOrElse { return Result.failure(it) }
        val existing = transactionDao.getAllOnce()
        val (missedRows, duplicates) = BankStatementParser.filterMissedRows(parseResult.rows, existing, accountId)
        return Result.success(
            StatementImportPreview(
                fileName = fileName.ifBlank { "Statement" },
                totalParsed = parseResult.rows.size,
                newRows = missedRows,
                duplicateCount = duplicates,
                openingBalancePaisa = parseResult.openingBalancePaisa,
                closingBalancePaisa = parseResult.closingBalancePaisa
            )
        )
    }

    suspend fun commitStatementImport(rows: List<StatementRow>, accountId: String): Int {
        if (rows.isEmpty()) return 0
        val accountName = accountDao.getById(accountId)?.name ?: "Bank Account"
        val entities = rows.map { row ->
            BankStatementParser.toTransactionEntity(row, accountId, accountName)
        }
        db.withTransaction {
            transactionDao.upsertAll(entities)
        }
        reconcileExistingInterAccountTransfers()
        triggerAutoSyncIfEnabled()
        return entities.size
    }

    suspend fun saveCategory(category: CategoryEntity) {
        categoryDao.upsert(category)
    }

    suspend fun deleteCategory(category: CategoryEntity) {
        if (!category.isDefault) {
            categoryDao.delete(category)
        }
    }

    suspend fun lookupCategoryForMerchant(counterparty: String): String? {
        val key = normalizeMerchantKey(counterparty)
        if (key.isEmpty()) return null
        return merchantRuleDao.find(key)?.categoryId
    }

    private suspend fun saveMerchantCategoryRule(counterparty: String, categoryId: String) {
        val key = normalizeMerchantKey(counterparty)
        if (key.length < 2) return
        merchantRuleDao.upsert(
            MerchantCategoryRuleEntity(
                normalizedMerchant = key,
                displayName = counterparty.trim(),
                categoryId = categoryId,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun saveBudget(periodKey: String, categoryId: String?, limitPaisa: Long) {
        val existing = budgetDao.getBudgetsForPeriodOnce(periodKey)
            .firstOrNull { it.periodKey == periodKey && it.categoryId == categoryId }
        val entity = existing?.copy(
            limitPaisa = limitPaisa,
            alert80Sent = false,
            alert100Sent = false
        ) ?: BudgetEntity(
            periodKey = periodKey,
            categoryId = categoryId,
            limitPaisa = limitPaisa
        )
        budgetDao.upsert(entity)
    }

    suspend fun deleteBudget(budgetId: String) {
        budgetDao.deleteById(budgetId)
    }

    // --- Sapati (Udharo) ---
    suspend fun saveSapati(record: SapatiEntity) {
        sapatiDao.upsert(record)
    }

    suspend fun recordSapatiRepayment(
        sapatiId: String,
        amountPaisa: Long,
        accountId: String,
        note: String = ""
    ) {
        if (amountPaisa <= 0L) return
        val existing = sapatiDao.getById(sapatiId) ?: return
        val newPaid = (existing.paidAmountPaisa + amountPaisa).coerceAtMost(existing.totalAmountPaisa)
        val settled = newPaid >= existing.totalAmountPaisa

        sapatiDao.insertRepayment(
            SapatiRepaymentEntity(
                sapatiId = sapatiId,
                amountPaisa = amountPaisa,
                accountId = accountId,
                note = note
            )
        )
        sapatiDao.upsert(
            existing.copy(
                paidAmountPaisa = newPaid,
                isSettled = settled
            )
        )
    }

    suspend fun deleteSapati(id: String) {
        sapatiDao.deleteById(id)
    }

    // --- Recurring Bills ---
    suspend fun saveRecurringBill(bill: RecurringBillEntity) {
        recurringBillDao.upsert(bill)
    }

    suspend fun deleteRecurringBill(id: String) {
        recurringBillDao.deleteById(id)
    }

    suspend fun markRecurringBillPaid(bill: RecurringBillEntity, periodKey: String) {
        val tx = TransactionEntity(
            type = TransactionType.EXPENSE,
            amountPaisa = bill.amountPaisa,
            accountId = bill.accountId,
            categoryId = bill.categoryId,
            counterparty = bill.title,
            paymentMethod = accountDao.getById(bill.accountId)?.name ?: "Bank Transfer",
            note = bill.note.ifBlank { "Recurring bill ($periodKey)" },
            source = TransactionSource.RECURRING,
            status = TransactionStatus.APPROVED
        )
        saveTransaction(tx, learnMerchantCategory = true)
        recurringBillDao.upsert(bill.copy(lastPaidPeriodKey = periodKey))
    }

    // --- Custom Parser Rules ---
    suspend fun saveCustomParserRule(rule: CustomParserRuleEntity) {
        customParserRuleDao.upsert(rule)
    }

    suspend fun deleteCustomParserRule(id: String) {
        customParserRuleDao.deleteById(id)
    }

    // --- Auto-Capture Ingestion (SMS & Push Notification) ---
    suspend fun scanSmsInboxForPeriod(
        calendarMode: CalendarMode,
        scope: SmsImportScope
    ): Result<Int> {
        val sinceMillis = BsDateConverter.getImportStartEpochMillis(calendarMode, scope)
        return scanSmsInboxSince(sinceMillis)
    }

    suspend fun scanSmsInboxSince(sinceMillis: Long): Result<Int> {
        return runCatching {
            ensureSeeded()
            // Cache rules, accounts, preferences, and merchant mappings ONCE for the entire batch
            val customRules = customParserRuleDao.getEnabledOnce()
            val accounts = accountDao.getAllAccountsOnce().filterNot { it.isArchived }
            val prefs = preferences.getSnapshot()
            val parsedBatch = mutableListOf<ParsedTransaction>()

            val projection = arrayOf(
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE
            )
            val selection = "${Telephony.Sms.DATE} >= ?"
            val selectionArgs = arrayOf(sinceMillis.toString())
            val sortOrder = "${Telephony.Sms.DATE} ASC"

            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val addrIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)
                while (cursor.moveToNext()) {
                    val body = if (bodyIdx >= 0) cursor.getString(bodyIdx).orEmpty() else ""
                    if (body.length < 10) continue
                    val sender = if (addrIdx >= 0) cursor.getString(addrIdx).orEmpty() else ""
                    val ts = if (dateIdx >= 0) cursor.getLong(dateIdx) else System.currentTimeMillis()
                    val parsed = NepalParserRegistry.parse(
                        sender = sender,
                        body = body,
                        timestamp = ts,
                        customRules = customRules
                    )
                    if (parsed != null) parsedBatch.add(parsed)
                }
            }

            if (parsedBatch.isNotEmpty()) {
                db.withTransaction {
                    for (parsed in parsedBatch) {
                        persistParsedTransactionInternal(
                            parsed = parsed,
                            source = TransactionSource.SMS,
                            cachedAccounts = accounts,
                            cachedPrefs = prefs,
                            triggerSyncAndBudget = false
                        )
                    }
                }
                reconcileExistingInterAccountTransfers()
                triggerAutoSyncIfEnabled()
            }
            parsedBatch.size
        }
    }

    /**
     * O(N) sliding-window pairing of opposite-direction transactions (EXPENSE + INCOME) across
     * two different saved accounts within 5 minutes into a single TRANSFER + optional Bank/Wallet Fees expense.
     */
    suspend fun reconcileExistingInterAccountTransfers(): Int {
        val all = transactionDao.getAllOnce().sortedBy { it.timestamp }
        if (all.size < 2) return 0

        val consumedIds = HashSet<String>()
        val toUpsert = mutableListOf<TransactionEntity>()
        val toDelete = mutableListOf<String>()
        val windowList = ArrayList<TransactionEntity>(8)
        var pairedCount = 0

        for (i in all.indices) {
            val txA = all[i]
            if (txA.id in consumedIds) continue
            if (txA.type != TransactionType.EXPENSE && txA.type != TransactionType.INCOME) continue

            windowList.clear()
            val maxTs = txA.timestamp + TransactionDeduplicator.TRANSFER_PAIR_WINDOW_MS
            var j = i + 1
            while (j < all.size && all[j].timestamp <= maxTs) {
                val cand = all[j]
                if (cand.id !in consumedIds &&
                    cand.accountId != txA.accountId &&
                    ((txA.type == TransactionType.EXPENSE && cand.type == TransactionType.INCOME) ||
                        (txA.type == TransactionType.INCOME && cand.type == TransactionType.EXPENSE))
                ) {
                    windowList.add(cand)
                }
                j++
            }
            if (windowList.isEmpty()) continue

            val decision = TransactionDeduplicator.evaluate(txA, windowList)
            if (decision is TransactionDeduplicator.DedupDecision.PairAsTransfer) {
                toUpsert.add(decision.transferTx)
                for (idToRemove in decision.replacedIds) {
                    if (idToRemove != decision.transferTx.id) {
                        toDelete.add(idToRemove)
                    }
                    consumedIds.add(idToRemove)
                }
                decision.feeExpenseTx?.let { feeTx ->
                    val existingFee = if (feeTx.referenceId.isNotBlank()) {
                        transactionDao.findByReferenceId(feeTx.referenceId)
                    } else null
                    if (existingFee == null) {
                        toUpsert.add(feeTx)
                    }
                }
                pairedCount++
            }
        }

        if (pairedCount > 0) {
            db.withTransaction {
                if (toUpsert.isNotEmpty()) transactionDao.upsertAll(toUpsert)
                if (toDelete.isNotEmpty()) transactionDao.deleteByIds(toDelete)
            }
            triggerAutoSyncIfEnabled()
        }
        return pairedCount
    }

    suspend fun ingestCapturedMessage(
        sender: String,
        body: String,
        source: TransactionSource,
        timestamp: Long = System.currentTimeMillis()
    ): TransactionEntity? {
        ensureSeeded()
        val customRules = customParserRuleDao.getEnabledOnce()
        val parsed = NepalParserRegistry.parse(
            sender = sender,
            body = body,
            timestamp = timestamp,
            customRules = customRules
        ) ?: return null
        return persistParsedTransaction(parsed, source)
    }

    suspend fun persistParsedTransaction(
        parsed: ParsedTransaction,
        source: TransactionSource
    ): TransactionEntity {
        val prefs = preferences.getSnapshot()
        val accounts = accountDao.getAllAccountsOnce().filterNot { it.isArchived }
        return persistParsedTransactionInternal(
            parsed = parsed,
            source = source,
            cachedAccounts = accounts,
            cachedPrefs = prefs,
            triggerSyncAndBudget = true
        )
    }

    private suspend fun persistParsedTransactionInternal(
        parsed: ParsedTransaction,
        source: TransactionSource,
        cachedAccounts: List<AccountEntity>,
        cachedPrefs: UserPreferences,
        triggerSyncAndBudget: Boolean
    ): TransactionEntity {
        val resolvedAccountId = matchAccountId(cachedAccounts, parsed.accountSource, parsed.accountLast4)

        parsed.reportedBalancePaisa?.let { reportedBal ->
            val targetAcc = cachedAccounts.firstOrNull { it.id == resolvedAccountId }
            if (targetAcc != null && parsed.timestamp >= targetAcc.lastReportedBalanceAt) {
                accountDao.updateReportedBalance(resolvedAccountId, reportedBal, parsed.timestamp)
            }
        }
        val resolvedToAccountId = if (parsed.type == TransactionType.TRANSFER) {
            val byLast4 = parsed.toAccountLast4.takeIf { it.isNotBlank() }?.let { l4 ->
                matchAccountId(cachedAccounts, "", l4)
            }
            val byHint = parsed.toAccountHint?.let { hint -> matchAccountId(cachedAccounts, hint, "") }
            (byLast4 ?: byHint)?.takeIf { it != resolvedAccountId }
        } else {
            null
        }

        val rememberedCategoryId = if (parsed.type != TransactionType.TRANSFER && parsed.counterparty.isNotBlank()) {
            lookupCategoryForMerchant(parsed.counterparty)
        } else {
            null
        }

        val autoCategoryId = rememberedCategoryId
            ?: com.mohar.app.data.parser.NepalAutoCategorizer.suggestCategoryId(
                type = parsed.type,
                counterparty = parsed.counterparty,
                remarks = parsed.remarks
            )

        val defaultCategoryId = when (parsed.type) {
            TransactionType.TRANSFER -> null
            TransactionType.INCOME -> autoCategoryId ?: DefaultSeedData.CAT_OTHER_INCOME_ID
            TransactionType.EXPENSE -> autoCategoryId ?: DefaultSeedData.CAT_OTHER_EXPENSE_ID
        }

        val autoApprove = cachedPrefs.autoApproveKnownMerchants &&
            (rememberedCategoryId != null || parsed.isSelfTransfer)

        val incoming = TransactionEntity(
            timestamp = parsed.timestamp,
            type = parsed.type,
            amountPaisa = parsed.amountPaisa,
            accountId = resolvedAccountId,
            toAccountId = resolvedToAccountId,
            categoryId = defaultCategoryId,
            counterparty = parsed.counterparty,
            paymentMethod = parsed.paymentMethod,
            note = parsed.remarks,
            source = source,
            status = if (autoApprove) TransactionStatus.APPROVED else TransactionStatus.PENDING,
            referenceId = parsed.referenceId,
            rawText = parsed.rawText
        )

        val windowCandidates = transactionDao.findNearbyInWindow(
            windowStart = incoming.timestamp - TransactionDeduplicator.TRANSFER_PAIR_WINDOW_MS,
            windowEnd = incoming.timestamp + TransactionDeduplicator.TRANSFER_PAIR_WINDOW_MS
        )
        val refCandidate = if (incoming.referenceId.isNotBlank()) {
            transactionDao.findByReferenceId(incoming.referenceId)
        } else {
            null
        }
        val allCandidates = (windowCandidates + listOfNotNull(refCandidate)).distinctBy { it.id }

        return when (val decision = TransactionDeduplicator.evaluate(incoming, allCandidates)) {
            is TransactionDeduplicator.DedupDecision.MergeIntoExisting -> {
                transactionDao.upsert(decision.merged)
                if (triggerSyncAndBudget) triggerAutoSyncIfEnabled()
                decision.merged
            }
            is TransactionDeduplicator.DedupDecision.PairAsTransfer -> {
                transactionDao.upsert(decision.transferTx)
                for (idToRemove in decision.replacedIds) {
                    if (idToRemove != decision.transferTx.id) {
                        transactionDao.deleteById(idToRemove)
                    }
                }
                decision.feeExpenseTx?.let { feeTx ->
                    val existingFee = if (feeTx.referenceId.isNotBlank()) {
                        transactionDao.findByReferenceId(feeTx.referenceId)
                    } else null
                    if (existingFee == null) {
                        transactionDao.upsert(feeTx)
                    }
                }
                if (triggerSyncAndBudget) triggerAutoSyncIfEnabled()
                decision.transferTx
            }
            is TransactionDeduplicator.DedupDecision.InsertNew -> {
                transactionDao.upsert(incoming)
                if (parsed.type == TransactionType.TRANSFER && parsed.feePaisa > 0L) {
                    val feeRef = parsed.referenceId.takeIf { it.isNotBlank() }?.let { "$it-FEE" } ?: ""
                    val existingFee = if (feeRef.isNotBlank()) transactionDao.findByReferenceId(feeRef) else null
                    if (existingFee == null) {
                        transactionDao.upsert(
                            TransactionEntity(
                                timestamp = parsed.timestamp,
                                type = TransactionType.EXPENSE,
                                amountPaisa = parsed.feePaisa,
                                accountId = resolvedAccountId,
                                categoryId = DefaultSeedData.CAT_FEES_ID,
                                counterparty = "Transfer Fee",
                                paymentMethod = parsed.paymentMethod,
                                note = parsed.remarks.ifBlank { "Transaction charge on transfer" },
                                source = source,
                                status = incoming.status,
                                referenceId = feeRef,
                                rawText = parsed.rawText
                            )
                        )
                    }
                }
                if (triggerSyncAndBudget) {
                    if (incoming.status == TransactionStatus.APPROVED && incoming.type == TransactionType.EXPENSE) {
                        checkBudgetThresholds(incoming)
                    }
                    triggerAutoSyncIfEnabled()
                }
                incoming
            }
        }
    }

    // --- Export / Import & Auto-Sync ---
    suspend fun exportToConfiguredFolder(): Result<Int> {
        val prefs = preferences.getSnapshot()
        val uri = prefs.syncFolderUri ?: return Result.failure(IllegalStateException("No sync folder selected."))
        return exportToFolderUri(uri)
    }

    suspend fun exportToFolderUri(treeUriString: String): Result<Int> {
        val transactions = transactionDao.getAllOnce()
        val accounts = accountDao.getAllAccountsOnce().associateBy { it.id }
        val categories = categoryDao.getAllOnce().associateBy { it.id }

        val csv = LedgerExportImport.exportCsv(transactions, accounts, categories)
        val jsonl = LedgerExportImport.exportJsonl(transactions, accounts, categories)

        return safSyncManager.writeSyncFiles(treeUriString, csv, jsonl).map {
            preferences.setLastSyncTimestamp(System.currentTimeMillis())
            transactions.size
        }
    }

    suspend fun importFromFileUri(fileUri: Uri, fileNameHint: String = ""): Result<ImportSummary> {
        val text = safSyncManager.readTextFromUri(fileUri).getOrElse { return Result.failure(it) }
        val isJsonl = fileNameHint.endsWith(".jsonl", ignoreCase = true) ||
            text.trimStart().startsWith("{")
        return Result.success(importFromRawText(text, isJsonl))
    }

    suspend fun importFromSyncFolder(): Result<ImportSummary> {
        val prefs = preferences.getSnapshot()
        val uri = prefs.syncFolderUri ?: return Result.failure(IllegalStateException("No sync folder selected."))
        val (name, text) = safSyncManager.readSyncFileFromFolder(uri, preferJsonl = false)
            .getOrElse { return Result.failure(it) }
        val isJsonl = name.endsWith(".jsonl", ignoreCase = true) || text.trimStart().startsWith("{")
        return Result.success(importFromRawText(text, isJsonl))
    }

    suspend fun importFromRawText(rawText: String, isJsonl: Boolean): ImportSummary {
        ensureSeeded()
        val rows = if (isJsonl) LedgerExportImport.parseJsonl(rawText) else LedgerExportImport.parseCsv(rawText)
        val existingList = transactionDao.getAllOnce()
        val existingIds = existingList.map { it.id }.toMutableSet()
        val existingRefs = existingList.mapNotNull { it.referenceId.takeIf { r -> r.isNotBlank() }?.lowercase() }.toMutableSet()

        val accounts = accountDao.getAllAccountsOnce().toMutableList()
        val categories = categoryDao.getAllOnce().toMutableList()

        var imported = 0
        var skipped = 0
        var failed = 0

        val toInsert = mutableListOf<TransactionEntity>()
        for (row in rows) {
            val refKey = row.referenceId.trim().lowercase()
            if (existingIds.contains(row.id) || (refKey.isNotEmpty() && existingRefs.contains(refKey))) {
                skipped++
                continue
            }
            val amountPaisa = CurrencyFormatter.parseRupeesStringToPaisa(row.amountNpr)
            if (amountPaisa == null || amountPaisa <= 0L) {
                failed++
                continue
            }

            val accId = resolveOrCreateAccountId(accounts, row.account)
            val toAccId = if (row.type == TransactionType.TRANSFER && row.toAccount.isNotBlank()) {
                resolveOrCreateAccountId(accounts, row.toAccount)
            } else {
                null
            }
            val catId = if (row.type != TransactionType.TRANSFER && row.category.isNotBlank()) {
                resolveOrCreateCategoryId(categories, row.category, row.type)
            } else {
                null
            }

            val entity = TransactionEntity(
                id = row.id,
                timestamp = LedgerExportImport.resolveRowTimestamp(row),
                type = row.type,
                amountPaisa = amountPaisa,
                accountId = accId,
                toAccountId = toAccId,
                categoryId = catId,
                counterparty = row.counterparty,
                paymentMethod = row.paymentMethod,
                sapatiPerson = row.sapatiPerson,
                tags = row.tags,
                note = row.note,
                source = row.source,
                status = row.status,
                referenceId = row.referenceId,
                rawText = row.rawText,
                receiptImagePath = row.receiptImagePath
            )
            toInsert.add(entity)
            existingIds.add(entity.id)
            if (refKey.isNotEmpty()) existingRefs.add(refKey)
            imported++
        }
        if (toInsert.isNotEmpty()) {
            db.withTransaction { transactionDao.upsertAll(toInsert) }
        }
        return ImportSummary(importedCount = imported, skippedDuplicates = skipped, failedRows = failed)
    }

    /**
     * Debounced + mutex-serialized SAF export so rapid imports/edits trigger at most ONE
     * clean write instead of N concurrent racing file writes.
     */
    private fun triggerAutoSyncIfEnabled() {
        pendingSyncJob?.cancel()
        pendingSyncJob = ioScope.launch {
            delay(1_500L)
            syncMutex.withLock {
                val prefs: UserPreferences = preferences.getSnapshot()
                if (prefs.autoSyncEnabled && !prefs.syncFolderUri.isNullOrBlank()) {
                    exportToFolderUri(prefs.syncFolderUri)
                }
            }
        }
    }

    private suspend fun checkBudgetThresholds(tx: TransactionEntity) {
        val prefs = preferences.getSnapshot()
        val period = BsDateConverter.currentPeriod(prefs.calendarMode)
        val (start, end) = period.toEpochRange()
        if (tx.timestamp !in start..end) return

        val budgets = budgetDao.getBudgetsForPeriodOnce(period.budgetPeriodKey)
        val categories = categoryDao.getAllOnce().associateBy { it.id }

        // Resolve effective budgets: period-specific overrides DEFAULT
        val effectiveBudgets = budgets
            .groupBy { it.categoryId }
            .mapValues { (_, list) ->
                list.firstOrNull { it.periodKey == period.budgetPeriodKey } ?: list.first()
            }
            .values

        for (budget in effectiveBudgets) {
            if (budget.limitPaisa <= 0L) continue
            val spent = if (budget.categoryId == null) {
                transactionDao.sumApprovedExpensesInRange(start, end)
            } else if (budget.categoryId == tx.categoryId) {
                transactionDao.sumApprovedCategoryExpensesInRange(budget.categoryId, start, end)
            } else {
                continue
            }

            val pct = ((spent * 100L) / budget.limitPaisa).toInt()
            val label = budget.categoryId?.let { categories[it]?.name ?: "Category" } ?: "Overall (${period.shortLabel()})"
            val notifId = (budget.id.hashCode() and 0x7FFFFFFF)

            if (pct >= 100 && !budget.alert100Sent) {
                MoharNotificationHelper.postBudgetAlert(context, notifId, label, pct, spent, budget.limitPaisa)
                budgetDao.updateAlertFlags(budget.id, alert80 = true, alert100 = true)
            } else if (pct >= 80 && !budget.alert80Sent) {
                MoharNotificationHelper.postBudgetAlert(context, notifId, label, pct, spent, budget.limitPaisa)
                budgetDao.updateAlertFlags(budget.id, alert80 = true, alert100 = budget.alert100Sent)
            }
        }
    }

    private fun matchAccountId(
        accounts: List<AccountEntity>,
        accountHint: String,
        last4: String
    ): String {
        val hintLower = accountHint.lowercase(Locale.ENGLISH)
        if (last4.isNotBlank()) {
            accounts.firstOrNull {
                it.last4Digits.isNotBlank() &&
                    (it.last4Digits == last4 || it.last4Digits.endsWith(last4) || last4.endsWith(it.last4Digits))
            }?.let { return it.id }
        }
        if (hintLower.isNotBlank()) {
            accounts.firstOrNull {
                it.name.equals(accountHint, ignoreCase = true) ||
                    (it.bankName.isNotBlank() && hintLower.contains(it.bankName.lowercase(Locale.ENGLISH))) ||
                    (it.bankName.isNotBlank() && it.bankName.lowercase(Locale.ENGLISH).contains(hintLower))
            }?.let { return it.id }
        }

        if (hintLower.contains("cash")) {
            accounts.firstOrNull { it.type == AccountType.CASH }?.let { return it.id }
        }
        if (hintLower.contains("esewa")) {
            accounts.firstOrNull { it.name.contains("esewa", ignoreCase = true) }?.let { return it.id }
        }
        if (hintLower.contains("khalti")) {
            accounts.firstOrNull { it.name.contains("khalti", ignoreCase = true) }?.let { return it.id }
        }
        accounts.firstOrNull { it.type == AccountType.BANK }?.let { return it.id }
        return accounts.firstOrNull()?.id ?: DefaultSeedData.ACCOUNT_BANK_ID
    }

    private suspend fun resolveOrCreateAccountId(
        cache: MutableList<AccountEntity>,
        accountName: String
    ): String {
        val trimmed = accountName.trim()
        if (trimmed.isEmpty()) return DefaultSeedData.ACCOUNT_CASH_ID
        cache.firstOrNull { it.name.equals(trimmed, ignoreCase = true) || it.id == trimmed }?.let { return it.id }

        val inferredType = when {
            trimmed.contains("cash", ignoreCase = true) -> AccountType.CASH
            trimmed.contains("esewa", ignoreCase = true) ||
                trimmed.contains("khalti", ignoreCase = true) -> AccountType.WALLET
            else -> AccountType.BANK
        }
        val created = AccountEntity(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            type = inferredType,
            bankName = if (inferredType == AccountType.BANK) trimmed else "",
            sortOrder = cache.size
        )
        accountDao.upsert(created)
        cache.add(created)
        return created.id
    }

    private suspend fun resolveOrCreateCategoryId(
        cache: MutableList<CategoryEntity>,
        categoryName: String,
        txType: TransactionType
    ): String {
        val trimmed = categoryName.trim()
        cache.firstOrNull { it.name.equals(trimmed, ignoreCase = true) || it.id == trimmed }?.let { return it.id }
        val catType = if (txType == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
        val created = CategoryEntity(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            type = catType,
            iconKey = "label",
            isDefault = false,
            sortOrder = cache.size
        )
        categoryDao.upsert(created)
        cache.add(created)
        return created.id
    }

    companion object {
        fun normalizeMerchantKey(raw: String): String =
            raw.trim().lowercase(Locale.ENGLISH).replace(Regex("""\s+"""), " ")

        fun computeAccountBalances(
            accounts: List<AccountEntity>,
            approvedTransactions: List<TransactionEntity>
        ): List<AccountWithBalance> {
            val deltas = HashMap<String, Long>(accounts.size)
            for (tx in approvedTransactions) {
                when (tx.type) {
                    TransactionType.EXPENSE -> {
                        deltas[tx.accountId] = (deltas[tx.accountId] ?: 0L) - tx.amountPaisa
                    }
                    TransactionType.INCOME -> {
                        deltas[tx.accountId] = (deltas[tx.accountId] ?: 0L) + tx.amountPaisa
                    }
                    TransactionType.TRANSFER -> {
                        deltas[tx.accountId] = (deltas[tx.accountId] ?: 0L) - tx.amountPaisa
                        tx.toAccountId?.let { dest ->
                            deltas[dest] = (deltas[dest] ?: 0L) + tx.amountPaisa
                        }
                    }
                }
            }
            return accounts.map { acc ->
                AccountWithBalance(
                    account = acc,
                    balancePaisa = acc.openingBalancePaisa + (deltas[acc.id] ?: 0L)
                )
            }
        }
    }
}
