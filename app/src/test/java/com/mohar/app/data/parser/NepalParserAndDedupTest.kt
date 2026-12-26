package com.mohar.app.data.parser

import com.mohar.app.data.db.CustomParserRuleEntity
import com.mohar.app.data.db.DefaultSeedData
import com.mohar.app.data.db.TransactionEntity
import com.mohar.app.data.db.TransactionSource
import com.mohar.app.data.db.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NepalParserAndDedupTest {

    @Test
    fun parsesEsewaPayment() {
        val sms = "You have paid NPR 650.00 to Bhat-Bhateni Supermarket via eSewa. Ref: ESW88312A"
        val parsed = NepalParserRegistry.parse("eSewa", sms, 1_700_000_000_000L)
        assertNotNull(parsed)
        assertEquals(65_000L, parsed!!.amountPaisa)
        assertEquals(TransactionType.EXPENSE, parsed.type)
        assertEquals("eSewa", parsed.accountSource)
        assertEquals("Bhat-Bhateni Supermarket", parsed.counterparty)
        assertEquals("ESW88312A", parsed.referenceId)
    }

    @Test
    fun parsesKhaltiPayment() {
        val sms = "Payment of Rs. 1,450.00 to WorldLink Communications was successful via Khalti. Txn ID: KHL99120"
        val parsed = NepalParserRegistry.parse("Khalti", sms, 1_700_000_000_000L)
        assertNotNull(parsed)
        assertEquals(145_000L, parsed!!.amountPaisa)
        assertEquals(TransactionType.EXPENSE, parsed.type)
        assertEquals("Khalti", parsed.accountSource)
        assertEquals("WorldLink Communications", parsed.counterparty)
        assertEquals("KHL99120", parsed.referenceId)
    }

    @Test
    fun parsesConnectIpsAndFonepay() {
        val cips = "ConnectIPS: Your Nabil Bank A/c XX4821 debited by NPR 25,000.00 transferred to Kathmandu Rent. Ref: CIPS7781"
        val p1 = NepalParserRegistry.parse("ConnectIPS", cips)
        assertNotNull(p1)
        assertEquals(2_500_000L, p1!!.amountPaisa)
        assertEquals(TransactionType.EXPENSE, p1.type)
        assertEquals("Nabil Bank", p1.accountSource)
        assertEquals("4821", p1.accountLast4)
        assertEquals("CIPS7781", p1.referenceId)

        val fp = "Fonepay QR payment of NPR 320.00 to Himalayan Java Coffee from Global IME A/c XX1109. Trace: FP44210"
        val p2 = NepalParserRegistry.parse("Fonepay", fp)
        assertNotNull(p2)
        assertEquals(32_000L, p2!!.amountPaisa)
        assertEquals(TransactionType.EXPENSE, p2.type)
        assertEquals("Global IME Bank", p2.accountSource)
        assertEquals("Himalayan Java Coffee", p2.counterparty)
    }

    @Test
    fun parsesNabilDebitAndGlobalImeCreditIgnoringAvailableBalance() {
        val nabil = "Dear Customer, Your A/c XXXX4821 has been debited by NPR 3,500.00 on 2026-12-26 for payment to Daraz Nepal. Ref: NB8821. Avail Bal: NPR 42,500.00"
        val pDebit = NepalParserRegistry.parse("NABIL_ALERT", nabil)
        assertNotNull(pDebit)
        assertEquals(350_000L, pDebit!!.amountPaisa)
        assertEquals(TransactionType.EXPENSE, pDebit.type)
        assertEquals("Nabil Bank", pDebit.accountSource)
        assertEquals("4821", pDebit.accountLast4)
        assertEquals(4_250_000L, pDebit.reportedBalancePaisa)

        val gibl = "Global IME Bank: Your A/c XXX1109 has been credited by NPR 85,000.00 received from Tech Nepal Pvt Ltd. Avail Bal: NPR 1,27,500.00"
        val pCredit = NepalParserRegistry.parse("GlobalIME", gibl)
        assertNotNull(pCredit)
        assertEquals(8_500_000L, pCredit!!.amountPaisa)
        assertEquals(TransactionType.INCOME, pCredit.type)
        assertEquals("Global IME Bank", pCredit.accountSource)
        assertEquals("Tech Nepal Pvt Ltd", pCredit.counterparty)
        assertEquals(12_750_000L, pCredit.reportedBalancePaisa)
    }

    @Test
    fun detectsAtmWithdrawalAndWalletLoadAsSelfTransfers() {
        val atm = "Everest Bank: Your A/c XX3310 debited NPR 10,000.00 for ATM Cash Withdrawal at New Road. Ref: ATM9912"
        val pAtm = NepalParserRegistry.parse("EBL", atm)
        assertNotNull(pAtm)
        assertEquals(TransactionType.TRANSFER, pAtm!!.type)
        assertEquals("Cash", pAtm.toAccountHint)
        assertTrue(pAtm.isSelfTransfer)

        val loadEsewa = "NIC Asia: Your A/c XX9012 is debited by NPR 5,000.00 for Load eSewa. Ref: NIC55102"
        val pLoad = NepalParserRegistry.parse("NICASIA", loadEsewa)
        assertNotNull(pLoad)
        assertEquals(TransactionType.TRANSFER, pLoad!!.type)
        assertEquals("eSewa", pLoad.toAccountHint)
        assertTrue(pLoad.isSelfTransfer)
    }

    @Test
    fun ignoresOtpMessagesAndSupportsCustomRegexRules() {
        val otp = "Your Nabil Bank OTP is 482910. Do not share this verification code with anyone."
        assertNull(NepalParserRegistry.parse("NABIL", otp))

        val customRule = CustomParserRuleEntity(
            name = "My Coop",
            senderFilter = "SAHAKARI",
            pattern = """Amount:\s*([0-9,]+\.?[0-9]*)\s*Shop:\s*([A-Za-z ]+)""",
            transactionType = TransactionType.EXPENSE,
            accountHint = "Sahakari Bank"
        )
        val parsed = NepalParserRegistry.parse(
            sender = "SAHAKARI",
            body = "Alert Amount: 1,200.00 Shop: Local Kirana",
            customRules = listOf(customRule)
        )
        assertNotNull(parsed)
        assertEquals(120_000L, parsed!!.amountPaisa)
        assertEquals("Local Kirana", parsed.counterparty)
        assertEquals("Sahakari Bank", parsed.accountSource)
    }

    @Test
    fun deduplicatesSmsAndPushNotificationWithin3Minutes() {
        val baseTime = 1_700_000_000_000L
        val fromNotif = TransactionEntity(
            id = "tx_1",
            timestamp = baseTime,
            type = TransactionType.EXPENSE,
            amountPaisa = 65_000L,
            accountId = "acc_esewa",
            counterparty = "Bhat-Bhateni",
            source = TransactionSource.NOTIFICATION,
            referenceId = ""
        )
        val fromSms = TransactionEntity(
            id = "tx_2",
            timestamp = baseTime + 90_000L, // 1.5 minutes later
            type = TransactionType.EXPENSE,
            amountPaisa = 65_000L,
            accountId = "acc_esewa",
            counterparty = "Bhat-Bhateni Supermarket",
            source = TransactionSource.SMS,
            referenceId = "ESW88312A"
        )

        val decision = TransactionDeduplicator.evaluate(fromSms, listOf(fromNotif))
        assertTrue(decision is TransactionDeduplicator.DedupDecision.MergeIntoExisting)
        val merged = (decision as TransactionDeduplicator.DedupDecision.MergeIntoExisting).merged
        assertEquals("tx_1", merged.id)
        assertEquals("ESW88312A", merged.referenceId)
        assertEquals("Bhat-Bhateni Supermarket", merged.counterparty)

        // Outside 3 minutes with different ref -> InsertNew
        val laterTx = fromSms.copy(id = "tx_3", timestamp = baseTime + 5 * 60_000L, referenceId = "OTHER_REF")
        val decisionLater = TransactionDeduplicator.evaluate(laterTx, listOf(fromNotif))
        assertTrue(decisionLater is TransactionDeduplicator.DedupDecision.InsertNew)
    }

    @Test
    fun pairsBankDebitAndWalletCreditIntoSingleSelfTransfer() {
        val t0 = 1_700_000_000_000L
        val bankDebit = TransactionEntity(
            id = "tx_bank",
            timestamp = t0,
            type = TransactionType.TRANSFER,
            amountPaisa = 500_000L,
            accountId = "acc_bank",
            toAccountId = "acc_esewa",
            counterparty = "Load eSewa",
            source = TransactionSource.SMS
        )
        val walletCredit = TransactionEntity(
            id = "tx_esewa",
            timestamp = t0 + 30_000L,
            type = TransactionType.INCOME,
            amountPaisa = 500_000L,
            accountId = "acc_esewa",
            counterparty = "Wallet Load",
            source = TransactionSource.NOTIFICATION
        )
        val decision = TransactionDeduplicator.evaluate(walletCredit, listOf(bankDebit))
        assertTrue(decision is TransactionDeduplicator.DedupDecision.MergeIntoExisting)
        val merged = (decision as TransactionDeduplicator.DedupDecision.MergeIntoExisting).merged
        assertEquals(TransactionType.TRANSFER, merged.type)
        assertEquals("acc_bank", merged.accountId)
        assertEquals("acc_esewa", merged.toAccountId)
    }

    @Test
    fun parsesRealWorldGbimeAndEblAlertFormats() {
        val gbimeCips = "Dear user, Your account ##1234 is debited by NPR 735 on 2026-12-17 11:01:35 by:CIPS/BHATBHATENI S MARKET/HBL"
        val p1 = NepalParserRegistry.parse("GBIME_ALERT", gbimeCips)
        assertNotNull(p1)
        assertEquals(73_500L, p1!!.amountPaisa)
        assertEquals(TransactionType.EXPENSE, p1.type)
        assertEquals("Global IME Bank", p1.accountSource)
        assertEquals("1234", p1.accountLast4)
        assertEquals("BHATBHATENI S MARKET", p1.counterparty)

        val gbimeFpqr = "Dear user, Your account ##1234 is debited by NPR 907 on 2026-12-16 15:06:50 by:FonePay:FPQR:1000001234"
        val p2 = NepalParserRegistry.parse("GBIME_ALERT", gbimeFpqr)
        assertNotNull(p2)
        assertEquals(90_700L, p2!!.amountPaisa)
        assertEquals("FonePay QR", p2.counterparty)
        assertEquals("1000001234", p2.referenceId)

        val gbimePayment = "Payment successful to NEA Payment with amount 851.00 and remarks MOS/NEA Payment/44667"
        val p3 = NepalParserRegistry.parse("GBIME_ALERT", gbimePayment)
        assertNotNull(p3)
        assertEquals(85_100L, p3!!.amountPaisa)
        assertEquals(TransactionType.EXPENSE, p3.type)
        assertEquals("NEA Payment", p3.counterparty)

        val eblCredit = "Dear Customer, Your A/c ###789 is credited by NPR 10,000.00 For: SAMPLE USER/GLOBAL. Never Share Password/OTP With Anyone"
        val p4 = NepalParserRegistry.parse("EBL_ALERT", eblCredit)
        assertNotNull(p4)
        assertEquals(1_000_000L, p4!!.amountPaisa)
        assertEquals(TransactionType.INCOME, p4.type)
        assertEquals("Everest Bank", p4.accountSource)
        assertEquals("789", p4.accountLast4)
        assertEquals("SAMPLE USER/GLOBAL", p4.counterparty)

        val gbimeInternal = "Withdrawn Rs 737.75 From A/C:###1234 To A/C:###5678 with Remarks:MOS//Bills charge:0"
        val p5 = NepalParserRegistry.parse("GBIME_ALERT", gbimeInternal)
        assertNotNull(p5)
        assertEquals(73_775L, p5!!.amountPaisa)
        assertEquals(TransactionType.TRANSFER, p5.type)

        val foreignUsd = "Dear user, Your account ##5678 is debited by USD 5.18 on 2026-12-16 by from:POS/Google One"
        assertNull(NepalParserRegistry.parse("GBIME_ALERT", foreignUsd))

        val esewaOtp = "Dear user,Please use OTP: 500386 to make online payment. For Help: 015970121. eSewa"
        assertNull(NepalParserRegistry.parse("eSewa_Alert", esewaOtp))
    }

    @Test
    fun extractsHumanRemarksAndRoutesImeToGlobalImeBank() {
        val mosSms = "Payment successful to eSewa with amount 550.00 and remarks MOS/eSewa/9800000001/groceries"
        val p1 = NepalParserRegistry.parse("GBIME_ALERT", mosSms)
        assertNotNull(p1)
        assertEquals("groceries", p1!!.remarks)
        assertEquals("Global IME Bank", p1.accountSource)

        val eblRent = "Dear Customer, Your A/c ###789 is debited by NPR 8,010.00 For: 9800000002/SAMPLE USER,rent/. Never Share Password/OTP With Anyone"
        val p2 = NepalParserRegistry.parse("EBL_ALERT", eblRent)
        assertNotNull(p2)
        assertEquals("rent", p2!!.remarks)

        val internalWithRemarks = "Withdrawn Rs 737.75 From A/C:###1234 To A/C:###5678 with Remarks:MOS//Bills and Utilities charge:0"
        val p3 = NepalParserRegistry.parse("GBIME_ALERT", internalWithRemarks)
        assertNotNull(p3)
        assertEquals("Bills and Utilities", p3!!.remarks)
        assertEquals("5678", p3.toAccountLast4)

        val imePaySms = "IME Pay: You have paid NPR 1,250.00 to Bhat-Bhateni. Ref: IME8821"
        val p4 = NepalParserRegistry.parse("IMEPay", imePaySms)
        assertNotNull(p4)
        assertEquals("Global IME Bank", p4!!.accountSource)
    }

    @Test
    fun pairsInterAccountTransfersBetweenTwoSavedAccountsAndSplitsChargeAsFeeExpense() {
        val t0 = 1_700_000_000_000L

        // Pair 1: ConnectIPS GIME (-10,008) -> EBL (+10,000) => Transfer 10,000 + Fee Expense 8.00
        val gimeDebit = TransactionEntity(
            id = "tx_gime_debit",
            timestamp = t0 + 60_000L,
            type = TransactionType.EXPENSE,
            amountPaisa = 1_000_800L,
            accountId = "acc_gime",
            counterparty = "CIPS-REF-001",
            paymentMethod = "ConnectIPS",
            source = TransactionSource.SMS,
            referenceId = "CIPS101"
        )
        val eblCredit = TransactionEntity(
            id = "tx_ebl_credit",
            timestamp = t0,
            type = TransactionType.INCOME,
            amountPaisa = 1_000_000L,
            accountId = "acc_ebl",
            counterparty = "SAMPLE USER/GLOBAL",
            paymentMethod = "Bank Transfer",
            note = "SAMPLE USER/GLOBAL",
            source = TransactionSource.SMS
        )
        val d1 = TransactionDeduplicator.evaluate(gimeDebit, listOf(eblCredit))
        assertTrue(d1 is TransactionDeduplicator.DedupDecision.PairAsTransfer)
        val pair1 = d1 as TransactionDeduplicator.DedupDecision.PairAsTransfer
        assertEquals(TransactionType.TRANSFER, pair1.transferTx.type)
        assertEquals(1_000_000L, pair1.transferTx.amountPaisa)
        assertEquals("acc_gime", pair1.transferTx.accountId)
        assertEquals("acc_ebl", pair1.transferTx.toAccountId)
        assertNotNull(pair1.feeExpenseTx)
        assertEquals(800L, pair1.feeExpenseTx!!.amountPaisa)
        assertEquals(TransactionType.EXPENSE, pair1.feeExpenseTx!!.type)
        assertEquals(DefaultSeedData.CAT_FEES_ID, pair1.feeExpenseTx!!.categoryId)
        assertEquals("acc_gime", pair1.feeExpenseTx!!.accountId)

        // Pair 2: Fonepay IBFT EBL (-8,010, remark "rent") -> GIME (+8,000) => Transfer 8,000 + Fee Expense 10.00
        val eblDebit = TransactionEntity(
            id = "tx_ebl_debit",
            timestamp = t0 + 10_000_000L,
            type = TransactionType.EXPENSE,
            amountPaisa = 801_000L,
            accountId = "acc_ebl",
            note = "rent",
            paymentMethod = "Bank Transfer",
            source = TransactionSource.SMS
        )
        val gimeCredit = TransactionEntity(
            id = "tx_gime_credit",
            timestamp = t0 + 10_060_000L,
            type = TransactionType.INCOME,
            amountPaisa = 800_000L,
            accountId = "acc_gime",
            counterparty = "FonePay IBFT",
            paymentMethod = "Fonepay",
            source = TransactionSource.SMS
        )
        val d2 = TransactionDeduplicator.evaluate(gimeCredit, listOf(eblDebit))
        assertTrue(d2 is TransactionDeduplicator.DedupDecision.PairAsTransfer)
        val pair2 = d2 as TransactionDeduplicator.DedupDecision.PairAsTransfer
        assertEquals(800_000L, pair2.transferTx.amountPaisa)
        assertEquals("acc_ebl", pair2.transferTx.accountId)
        assertEquals("acc_gime", pair2.transferTx.toAccountId)
        assertEquals("rent", pair2.transferTx.note)
        assertNotNull(pair2.feeExpenseTx)
        assertEquals(1_000L, pair2.feeExpenseTx!!.amountPaisa)
        assertEquals("acc_ebl", pair2.feeExpenseTx!!.accountId)
    }
}
