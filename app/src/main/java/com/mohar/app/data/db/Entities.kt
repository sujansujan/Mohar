package com.mohar.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.mohar.app.util.bsdate.CalendarMode
import java.util.UUID

enum class AccountType { CASH, WALLET, BANK }
enum class CategoryType { EXPENSE, INCOME }
enum class TransactionType { EXPENSE, INCOME, TRANSFER }
enum class TransactionStatus { APPROVED, PENDING }
enum class TransactionSource { MANUAL, SMS, NOTIFICATION, OCR, IMPORT, RECONCILE, RECURRING }
enum class SapatiType { LENT, BORROWED }

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: AccountType,
    val bankName: String = "",
    val last4Digits: String = "",
    val openingBalancePaisa: Long = 0L,
    val lastReportedBalancePaisa: Long? = null,
    val lastReportedBalanceAt: Long = 0L,
    val isArchived: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: CategoryType,
    val iconKey: String = "category",
    val isDefault: Boolean = false,
    val sortOrder: Int = 0
)

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["timestamp"]),
        Index(value = ["status", "timestamp"]),
        Index(value = ["accountId", "status"]),
        Index(value = ["toAccountId", "status"]),
        Index(value = ["referenceId"])
    ]
)
data class TransactionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val type: TransactionType,
    val amountPaisa: Long,
    val accountId: String,
    val toAccountId: String? = null,
    val categoryId: String? = null,
    val counterparty: String = "",
    val paymentMethod: String = "",
    val sapatiPerson: String = "",
    val tags: String = "",
    val note: String = "",
    val source: TransactionSource = TransactionSource.MANUAL,
    val status: TransactionStatus = TransactionStatus.APPROVED,
    val referenceId: String = "",
    val rawText: String = "",
    val receiptImagePath: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "budgets",
    indices = [Index(value = ["periodKey", "categoryId"], unique = true)]
)
data class BudgetEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val periodKey: String, // e.g. "BS-2083-09", "AD-2026-12", or "DEFAULT"
    val categoryId: String?, // null means Overall Monthly Budget
    val limitPaisa: Long,
    val alert80Sent: Boolean = false,
    val alert100Sent: Boolean = false
)

@Entity(tableName = "sapati_records")
data class SapatiEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val personName: String,
    val type: SapatiType,
    val totalAmountPaisa: Long,
    val paidAmountPaisa: Long = 0L,
    val accountId: String,
    val timestamp: Long = System.currentTimeMillis(),
    val dueDateMillis: Long? = null,
    val note: String = "",
    val isSettled: Boolean = false
) {
    val remainingPaisa: Long
        get() = (totalAmountPaisa - paidAmountPaisa).coerceAtLeast(0L)
}

@Entity(
    tableName = "sapati_repayments",
    indices = [Index(value = ["sapatiId"])]
)
data class SapatiRepaymentEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val sapatiId: String,
    val amountPaisa: Long,
    val accountId: String,
    val timestamp: Long = System.currentTimeMillis(),
    val note: String = ""
)

@Entity(tableName = "recurring_bills")
data class RecurringBillEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val amountPaisa: Long,
    val categoryId: String,
    val accountId: String,
    val dayOfMonth: Int = 1,
    val calendarMode: CalendarMode = CalendarMode.BS,
    val reminderDaysBefore: Int = 2,
    val isActive: Boolean = true,
    val lastPaidPeriodKey: String? = null,
    val lastRemindedPeriodKey: String? = null,
    val note: String = ""
)

@Entity(tableName = "merchant_category_rules")
data class MerchantCategoryRuleEntity(
    @PrimaryKey val normalizedMerchant: String,
    val displayName: String,
    val categoryId: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_parser_rules")
data class CustomParserRuleEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val senderFilter: String = "",
    val pattern: String,
    val transactionType: TransactionType = TransactionType.EXPENSE,
    val accountHint: String = "",
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)
