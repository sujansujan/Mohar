package com.mohar.app.data.parser

import com.mohar.app.data.db.DefaultSeedData
import com.mohar.app.data.db.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NepalAutoCategorizerTest {

    @Test
    fun categorizesRomanizedNepaliFoodAndGroceries() {
        assertEquals(
            DefaultSeedData.CAT_FOOD_ID,
            NepalAutoCategorizer.suggestCategoryId(TransactionType.EXPENSE, "Local Cafe", "khaja ra chiya")
        )
        assertEquals(
            DefaultSeedData.CAT_FOOD_ID,
            NepalAutoCategorizer.suggestCategoryId(TransactionType.EXPENSE, "Newari Kitchen", "choila ra bara")
        )
        assertEquals(
            DefaultSeedData.CAT_GROCERIES_ID,
            NepalAutoCategorizer.suggestCategoryId(TransactionType.EXPENSE, "Kirana Pasal", "chamal dal tel")
        )
        assertEquals(
            DefaultSeedData.CAT_GROCERIES_ID,
            NepalAutoCategorizer.suggestCategoryId(TransactionType.EXPENSE, "Kalimati", "tarkari aalu pyaj")
        )
    }

    @Test
    fun categorizesRentTransportUtilitiesMobileHealthShopping() {
        assertEquals(
            DefaultSeedData.CAT_RENT_ID,
            NepalAutoCategorizer.suggestCategoryId(TransactionType.EXPENSE, "Landlord", "Poush kotha bhada")
        )
        assertEquals(
            DefaultSeedData.CAT_TRANSPORT_ID,
            NepalAutoCategorizer.suggestCategoryId(TransactionType.EXPENSE, "Pathao Ride", "bus bhada")
        )
        assertEquals(
            DefaultSeedData.CAT_UTILITIES_ID,
            NepalAutoCategorizer.suggestCategoryId(TransactionType.EXPENSE, "NEA", "batti bill & khanepani")
        )
        assertEquals(
            DefaultSeedData.CAT_MOBILE_ID,
            NepalAutoCategorizer.suggestCategoryId(TransactionType.EXPENSE, "NTC", "data pack topup")
        )
        assertEquals(
            DefaultSeedData.CAT_HEALTH_ID,
            NepalAutoCategorizer.suggestCategoryId(TransactionType.EXPENSE, "Pharmacy", "ausadhi")
        )
        assertEquals(
            DefaultSeedData.CAT_SHOPPING_ID,
            NepalAutoCategorizer.suggestCategoryId(TransactionType.EXPENSE, "Daraz", "kapada ra jutta")
        )
        assertEquals(
            DefaultSeedData.CAT_SHOPPING_ID,
            NepalAutoCategorizer.suggestCategoryId(TransactionType.EXPENSE, "Electronics Store", "phone charger")
        )
    }

    @Test
    fun categorizesDevanagariRemarksAndIncome() {
        assertEquals(
            DefaultSeedData.CAT_FOOD_ID,
            NepalAutoCategorizer.suggestCategoryId(TransactionType.EXPENSE, "", "खाजा र चिया")
        )
        assertEquals(
            DefaultSeedData.CAT_GROCERIES_ID,
            NepalAutoCategorizer.suggestCategoryId(TransactionType.EXPENSE, "", "तरकारी र चामल")
        )
        assertEquals(
            DefaultSeedData.CAT_RENT_ID,
            NepalAutoCategorizer.suggestCategoryId(TransactionType.EXPENSE, "", "कोठाभाडा")
        )
        assertEquals(
            DefaultSeedData.CAT_UTILITIES_ID,
            NepalAutoCategorizer.suggestCategoryId(TransactionType.EXPENSE, "", "बिजुली र खानेपानी")
        )
        assertEquals(
            DefaultSeedData.CAT_HEALTH_ID,
            NepalAutoCategorizer.suggestCategoryId(TransactionType.EXPENSE, "", "औषधि")
        )
        assertEquals(
            DefaultSeedData.CAT_SALARY_ID,
            NepalAutoCategorizer.suggestCategoryId(TransactionType.INCOME, "Employer", "मंसिर तलब")
        )
        assertEquals(
            DefaultSeedData.CAT_SALARY_ID,
            NepalAutoCategorizer.suggestCategoryId(TransactionType.INCOME, "Bank", "quarterly byaj")
        )
        assertEquals(
            DefaultSeedData.CAT_CASHBACK_ID,
            NepalAutoCategorizer.suggestCategoryId(TransactionType.INCOME, "Merchant", "paisa firta")
        )
    }

    @Test
    fun enforcesWordBoundariesForShortKeywordsAndSkipsTransfers() {
        // "hotel" contains "tel" (oil/groceries) -> must match Food ("hotel"), not Groceries ("tel")
        assertEquals(
            DefaultSeedData.CAT_FOOD_ID,
            NepalAutoCategorizer.suggestCategoryId(TransactionType.EXPENSE, "Hotel Yak", "dinner")
        )
        // "coffee" contains "fee" -> must match Food ("coffee"), not Fees ("fee")
        assertEquals(
            DefaultSeedData.CAT_FOOD_ID,
            NepalAutoCategorizer.suggestCategoryId(TransactionType.EXPENSE, "Himalayan Java Coffee", "")
        )
        // "taxi" contains "tax" -> must match Transport ("taxi"), not Fees ("tax")
        assertEquals(
            DefaultSeedData.CAT_TRANSPORT_ID,
            NepalAutoCategorizer.suggestCategoryId(TransactionType.EXPENSE, "Airport Taxi", "")
        )
        // Transfers never auto-categorize
        assertNull(
            NepalAutoCategorizer.suggestCategoryId(TransactionType.TRANSFER, "Load eSewa", "khaja")
        )
    }
}
