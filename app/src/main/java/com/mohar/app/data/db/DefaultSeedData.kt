package com.mohar.app.data.db

object DefaultSeedData {
    const val ACCOUNT_CASH_ID = "acc_cash"
    const val ACCOUNT_ESEWA_ID = "acc_esewa"
    const val ACCOUNT_KHALTI_ID = "acc_khalti"
    const val ACCOUNT_BANK_ID = "acc_bank"

    const val CAT_FOOD_ID = "cat_food_chiya"
    const val CAT_GROCERIES_ID = "cat_groceries"
    const val CAT_TRANSPORT_ID = "cat_transport"
    const val CAT_UTILITIES_ID = "cat_utilities"
    const val CAT_MOBILE_ID = "cat_mobile_topup"
    const val CAT_RENT_ID = "cat_rent"
    const val CAT_SHOPPING_ID = "cat_shopping"
    const val CAT_HEALTH_ID = "cat_health"
    const val CAT_ENTERTAINMENT_ID = "cat_entertainment"
    const val CAT_FEES_ID = "cat_bank_fees"
    const val CAT_UNCATEGORIZED_CASH_ID = "cat_uncategorized_cash"
    const val CAT_OTHER_EXPENSE_ID = "cat_other_expense"

    const val CAT_SALARY_ID = "cat_salary"
    const val CAT_CASHBACK_ID = "cat_cashback"
    const val CAT_OTHER_INCOME_ID = "cat_other_income"

    fun defaultAccounts(): List<AccountEntity> = listOf(
        AccountEntity(
            id = ACCOUNT_CASH_ID,
            name = "Cash",
            type = AccountType.CASH,
            sortOrder = 0
        ),
        AccountEntity(
            id = ACCOUNT_ESEWA_ID,
            name = "eSewa",
            type = AccountType.WALLET,
            sortOrder = 1
        ),
        AccountEntity(
            id = ACCOUNT_KHALTI_ID,
            name = "Khalti",
            type = AccountType.WALLET,
            sortOrder = 2
        ),
        AccountEntity(
            id = ACCOUNT_BANK_ID,
            name = "Bank Account",
            type = AccountType.BANK,
            bankName = "",
            last4Digits = "",
            sortOrder = 3
        )
    )

    fun defaultCategories(): List<CategoryEntity> = listOf(
        CategoryEntity(CAT_FOOD_ID, "Food & Chiya", CategoryType.EXPENSE, "coffee", true, 0),
        CategoryEntity(CAT_GROCERIES_ID, "Groceries", CategoryType.EXPENSE, "shopping_basket", true, 1),
        CategoryEntity(CAT_TRANSPORT_ID, "Transport & Ride-share", CategoryType.EXPENSE, "directions_car", true, 2),
        CategoryEntity(CAT_UTILITIES_ID, "Utilities (NEA/Khanepani/ISP)", CategoryType.EXPENSE, "bolt", true, 3),
        CategoryEntity(CAT_MOBILE_ID, "Mobile & Top-up", CategoryType.EXPENSE, "smartphone", true, 4),
        CategoryEntity(CAT_RENT_ID, "Rent", CategoryType.EXPENSE, "home", true, 5),
        CategoryEntity(CAT_SHOPPING_ID, "Shopping", CategoryType.EXPENSE, "shopping_bag", true, 6),
        CategoryEntity(CAT_HEALTH_ID, "Health", CategoryType.EXPENSE, "medical_services", true, 7),
        CategoryEntity(CAT_ENTERTAINMENT_ID, "Entertainment", CategoryType.EXPENSE, "movie", true, 8),
        CategoryEntity(CAT_FEES_ID, "Bank/Wallet Fees", CategoryType.EXPENSE, "account_balance", true, 9),
        CategoryEntity(CAT_UNCATEGORIZED_CASH_ID, "Uncategorized Cash", CategoryType.EXPENSE, "payments", true, 10),
        CategoryEntity(CAT_OTHER_EXPENSE_ID, "Other", CategoryType.EXPENSE, "more_horiz", true, 11),
        CategoryEntity(CAT_SALARY_ID, "Salary", CategoryType.INCOME, "work", true, 12),
        CategoryEntity(CAT_CASHBACK_ID, "Cashback", CategoryType.INCOME, "redeem", true, 13),
        CategoryEntity(CAT_OTHER_INCOME_ID, "Other Income", CategoryType.INCOME, "savings", true, 14)
    )
}
