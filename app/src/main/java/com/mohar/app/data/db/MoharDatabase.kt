package com.mohar.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        SapatiEntity::class,
        SapatiRepaymentEntity::class,
        RecurringBillEntity::class,
        MerchantCategoryRuleEntity::class,
        CustomParserRuleEntity::class
    ],
    version = 3,
    exportSchema = true
)
@TypeConverters(MoharTypeConverters::class)
abstract class MoharDatabase : RoomDatabase() {

    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun sapatiDao(): SapatiDao
    abstract fun recurringBillDao(): RecurringBillDao
    abstract fun merchantCategoryRuleDao(): MerchantCategoryRuleDao
    abstract fun customParserRuleDao(): CustomParserRuleDao

    companion object {
        const val DB_NAME = "mohar_ledger.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE accounts ADD COLUMN lastReportedBalancePaisa INTEGER")
                db.execSQL("ALTER TABLE accounts ADD COLUMN lastReportedBalanceAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP INDEX IF EXISTS `index_transactions_status`")
                db.execSQL("DROP INDEX IF EXISTS `index_transactions_accountId`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_status_timestamp` ON `transactions` (`status`, `timestamp`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_accountId_status` ON `transactions` (`accountId`, `status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_toAccountId_status` ON `transactions` (`toAccountId`, `status`)")
            }
        }

        @Volatile
        private var INSTANCE: MoharDatabase? = null

        fun getInstance(context: Context): MoharDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MoharDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
