package com.mohar.app.data.db

import androidx.room.TypeConverter
import com.mohar.app.util.bsdate.CalendarMode

class MoharTypeConverters {
    @TypeConverter fun fromAccountType(v: AccountType): String = v.name
    @TypeConverter fun toAccountType(v: String): AccountType = AccountType.valueOf(v)

    @TypeConverter fun fromCategoryType(v: CategoryType): String = v.name
    @TypeConverter fun toCategoryType(v: String): CategoryType = CategoryType.valueOf(v)

    @TypeConverter fun fromTransactionType(v: TransactionType): String = v.name
    @TypeConverter fun toTransactionType(v: String): TransactionType = TransactionType.valueOf(v)

    @TypeConverter fun fromTransactionStatus(v: TransactionStatus): String = v.name
    @TypeConverter fun toTransactionStatus(v: String): TransactionStatus = TransactionStatus.valueOf(v)

    @TypeConverter fun fromTransactionSource(v: TransactionSource): String = v.name
    @TypeConverter fun toTransactionSource(v: String): TransactionSource = TransactionSource.valueOf(v)

    @TypeConverter fun fromSapatiType(v: SapatiType): String = v.name
    @TypeConverter fun toSapatiType(v: String): SapatiType = SapatiType.valueOf(v)

    @TypeConverter fun fromCalendarMode(v: CalendarMode): String = v.name
    @TypeConverter fun toCalendarMode(v: String): CalendarMode = CalendarMode.valueOf(v)
}
