package com.mohar.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts WHERE isArchived = 0 ORDER BY sortOrder ASC, name ASC")
    fun observeActiveAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY sortOrder ASC, name ASC")
    suspend fun getAllAccountsOnce(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(account: AccountEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(accounts: List<AccountEntity>)

    @Update
    suspend fun update(account: AccountEntity)

    @Query("UPDATE accounts SET isArchived = 1 WHERE id = :id")
    suspend fun archive(id: String)

    @Query("UPDATE accounts SET lastReportedBalancePaisa = :balancePaisa, lastReportedBalanceAt = :reportedAt WHERE id = :id")
    suspend fun updateReportedBalance(id: String, balancePaisa: Long?, reportedAt: Long)

    @Query("SELECT COUNT(*) FROM accounts")
    suspend fun count(): Int
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY type ASC, sortOrder ASC, name ASC")
    fun observeAllCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY type ASC, sortOrder ASC, name ASC")
    suspend fun getAllOnce(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CategoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(categories: List<CategoryEntity>)

    @Delete
    suspend fun delete(category: CategoryEntity)

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int
}

data class AccountDeltaProjection(
    val accId: String,
    val netDeltaPaisa: Long
)

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE status = 'APPROVED' ORDER BY timestamp DESC")
    fun observeApproved(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE status = 'PENDING' ORDER BY timestamp DESC")
    fun observePending(): Flow<List<TransactionEntity>>

    @Query(
        "SELECT * FROM transactions WHERE status = 'APPROVED' " +
            "AND timestamp >= :startMillis AND timestamp <= :endMillis ORDER BY timestamp DESC"
    )
    fun observeApprovedInRange(startMillis: Long, endMillis: Long): Flow<List<TransactionEntity>>

    /**
     * SQL-pushed account balance aggregation — computes net deltas across all approved transactions
     * directly inside SQLite instead of deserializing lifetime TransactionEntity rows into JVM RAM.
     */
    @Query(
        "SELECT accId, SUM(delta) AS netDeltaPaisa FROM (" +
            "SELECT accountId AS accId, " +
            "CASE WHEN type = 'INCOME' THEN amountPaisa ELSE -amountPaisa END AS delta " +
            "FROM transactions WHERE status = 'APPROVED' " +
            "UNION ALL " +
            "SELECT toAccountId AS accId, amountPaisa AS delta " +
            "FROM transactions WHERE status = 'APPROVED' AND type = 'TRANSFER' AND toAccountId IS NOT NULL" +
            ") GROUP BY accId"
    )
    fun observeApprovedAccountDeltas(): Flow<List<AccountDeltaProjection>>

    @Query(
        "SELECT COALESCE(SUM(delta), 0) FROM (" +
            "SELECT CASE WHEN type = 'INCOME' THEN amountPaisa ELSE -amountPaisa END AS delta " +
            "FROM transactions WHERE status = 'APPROVED' AND accountId = :accountId " +
            "UNION ALL " +
            "SELECT amountPaisa AS delta " +
            "FROM transactions WHERE status = 'APPROVED' AND type = 'TRANSFER' AND toAccountId = :accountId" +
            ")"
    )
    suspend fun getApprovedDeltaForAccountOnce(accountId: String): Long

    @Query("UPDATE transactions SET status = 'APPROVED', updatedAt = :now WHERE status = 'PENDING'")
    suspend fun approveAllPendingBulk(now: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(transactions: List<TransactionEntity>)

    @Query("SELECT * FROM transactions WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<TransactionEntity>

    @Query("DELETE FROM transactions WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("SELECT * FROM transactions ORDER BY timestamp DESC")
    suspend fun getAllOnce(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE referenceId = :refId AND referenceId != '' LIMIT 1")
    suspend fun findByReferenceId(refId: String): TransactionEntity?

    @Query(
        "SELECT * FROM transactions WHERE timestamp >= :windowStart AND timestamp <= :windowEnd " +
            "AND amountPaisa = :amountPaisa"
    )
    suspend fun findPotentialDuplicates(
        amountPaisa: Long,
        windowStart: Long,
        windowEnd: Long
    ): List<TransactionEntity>

    @Query(
        "SELECT * FROM transactions WHERE timestamp >= :windowStart AND timestamp <= :windowEnd " +
            "ORDER BY timestamp DESC"
    )
    suspend fun findNearbyInWindow(
        windowStart: Long,
        windowEnd: Long
    ): List<TransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(transaction: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(transaction: TransactionEntity): Long

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query(
        "SELECT COALESCE(SUM(amountPaisa), 0) FROM transactions " +
            "WHERE status = 'APPROVED' AND type = 'EXPENSE' " +
            "AND timestamp >= :startMillis AND timestamp <= :endMillis"
    )
    suspend fun sumApprovedExpensesInRange(startMillis: Long, endMillis: Long): Long

    @Query(
        "SELECT COALESCE(SUM(amountPaisa), 0) FROM transactions " +
            "WHERE status = 'APPROVED' AND type = 'EXPENSE' AND categoryId = :categoryId " +
            "AND timestamp >= :startMillis AND timestamp <= :endMillis"
    )
    suspend fun sumApprovedCategoryExpensesInRange(
        categoryId: String,
        startMillis: Long,
        endMillis: Long
    ): Long
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets")
    fun observeAllBudgets(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE periodKey = :periodKey OR periodKey = 'DEFAULT'")
    fun observeBudgetsForPeriod(periodKey: String): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE periodKey = :periodKey OR periodKey = 'DEFAULT'")
    suspend fun getBudgetsForPeriodOnce(periodKey: String): List<BudgetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(budget: BudgetEntity)

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE budgets SET alert80Sent = :alert80, alert100Sent = :alert100 WHERE id = :id")
    suspend fun updateAlertFlags(id: String, alert80: Boolean, alert100: Boolean)
}

@Dao
interface SapatiDao {
    @Query("SELECT * FROM sapati_records ORDER BY isSettled ASC, timestamp DESC")
    fun observeAll(): Flow<List<SapatiEntity>>

    @Query("SELECT * FROM sapati_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SapatiEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: SapatiEntity)

    @Query("DELETE FROM sapati_records WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT * FROM sapati_repayments WHERE sapatiId = :sapatiId ORDER BY timestamp DESC")
    fun observeRepayments(sapatiId: String): Flow<List<SapatiRepaymentEntity>>

    @Query("SELECT * FROM sapati_repayments ORDER BY timestamp DESC")
    fun observeAllRepayments(): Flow<List<SapatiRepaymentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRepayment(repayment: SapatiRepaymentEntity)
}

@Dao
interface RecurringBillDao {
    @Query("SELECT * FROM recurring_bills ORDER BY dayOfMonth ASC, title ASC")
    fun observeAll(): Flow<List<RecurringBillEntity>>

    @Query("SELECT * FROM recurring_bills WHERE isActive = 1")
    suspend fun getActiveOnce(): List<RecurringBillEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(bill: RecurringBillEntity)

    @Query("DELETE FROM recurring_bills WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface MerchantCategoryRuleDao {
    @Query("SELECT * FROM merchant_category_rules")
    fun observeAll(): Flow<List<MerchantCategoryRuleEntity>>

    @Query("SELECT * FROM merchant_category_rules WHERE normalizedMerchant = :key LIMIT 1")
    suspend fun find(key: String): MerchantCategoryRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: MerchantCategoryRuleEntity)
}

@Dao
interface CustomParserRuleDao {
    @Query("SELECT * FROM custom_parser_rules ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<CustomParserRuleEntity>>

    @Query("SELECT * FROM custom_parser_rules WHERE isEnabled = 1 ORDER BY createdAt DESC")
    suspend fun getEnabledOnce(): List<CustomParserRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: CustomParserRuleEntity)

    @Query("DELETE FROM custom_parser_rules WHERE id = :id")
    suspend fun deleteById(id: String)
}
