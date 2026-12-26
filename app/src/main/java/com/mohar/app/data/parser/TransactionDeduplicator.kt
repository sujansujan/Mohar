package com.mohar.app.data.parser

import com.mohar.app.data.db.DefaultSeedData
import com.mohar.app.data.db.TransactionEntity
import com.mohar.app.data.db.TransactionSource
import com.mohar.app.data.db.TransactionType
import java.util.UUID
import kotlin.math.abs

/**
 * Smart deduplicator & inter-account transfer+fee pairing engine.
 *
 * Rules:
 * 1. Exact non-empty referenceId match -> Duplicate (merge richer metadata).
 * 2. Within 3 minutes (180s), same amount, same direction/type, and same account -> Duplicate (merge).
 * 3. Within 5 minutes (300s), opposite directions (EXPENSE vs INCOME) across ANY two different saved accounts:
 *    - If debit == credit -> Pair into a single TRANSFER (fromAccount -> toAccount).
 *    - If debit > credit and the difference (fee) is within typical Nepal interbank charges
 *      (Rs. 1..500 and <= max(5% of transfer, Rs. 25), e.g., ConnectIPS Rs. 8 or Fonepay IBFT Rs. 10)
 *      -> Pair into a TRANSFER for `credit` amount PLUS a companion EXPENSE categorized as `Bank/Wallet Fees`!
 */
object TransactionDeduplicator {

    const val DEDUP_WINDOW_MS: Long = 3L * 60L * 1000L         // 3 minutes for SMS + Push dupes
    const val TRANSFER_PAIR_WINDOW_MS: Long = 5L * 60L * 1000L // 5 minutes for inter-bank SMS lag
    const val MAX_TRANSFER_FEE_PAISA: Long = 50_000L           // Rs. 500 max interbank fee cap

    sealed class DedupDecision {
        data object InsertNew : DedupDecision()
        data class MergeIntoExisting(val merged: TransactionEntity, val reason: String) : DedupDecision()
        data class PairAsTransfer(
            val transferTx: TransactionEntity,
            val feeExpenseTx: TransactionEntity?,
            val replacedIds: List<String>,
            val reason: String
        ) : DedupDecision()
    }

    fun evaluate(
        incoming: TransactionEntity,
        candidates: List<TransactionEntity>
    ): DedupDecision {
        // 1. Exact Reference ID match
        if (incoming.referenceId.isNotBlank()) {
            val byRef = candidates.firstOrNull {
                it.referenceId.isNotBlank() &&
                    it.referenceId.equals(incoming.referenceId, ignoreCase = true)
            }
            if (byRef != null) {
                return DedupDecision.MergeIntoExisting(
                    merged = mergeMetadata(existing = byRef, incoming = incoming),
                    reason = "Matched referenceId ${incoming.referenceId}"
                )
            }
        }

        // 2. Exact-amount duplicate within 3 minutes on same account & direction
        val nearbySameAmount = candidates.filter { existing ->
            existing.amountPaisa == incoming.amountPaisa &&
                abs(existing.timestamp - incoming.timestamp) <= DEDUP_WINDOW_MS
        }

        for (existing in nearbySameAmount) {
            val sameDirectionAndAccount =
                existing.type == incoming.type &&
                    existing.accountId == incoming.accountId &&
                    (existing.type != TransactionType.TRANSFER ||
                        existing.toAccountId == null ||
                        incoming.toAccountId == null ||
                        existing.toAccountId == incoming.toAccountId)

            if (sameDirectionAndAccount) {
                return DedupDecision.MergeIntoExisting(
                    merged = mergeMetadata(existing = existing, incoming = incoming),
                    reason = "Duplicate SMS/Notification within 3 minutes"
                )
            }

            // Existing transfer + arriving second leg (same amount)
            val isTransferAndLeg =
                (existing.type == TransactionType.TRANSFER &&
                    (incoming.type == TransactionType.EXPENSE || incoming.type == TransactionType.INCOME) &&
                    (incoming.accountId == existing.accountId || incoming.accountId == existing.toAccountId)) ||
                    (incoming.type == TransactionType.TRANSFER &&
                        (existing.type == TransactionType.EXPENSE || existing.type == TransactionType.INCOME) &&
                        (existing.accountId == incoming.accountId || existing.accountId == incoming.toAccountId))

            if (isTransferAndLeg) {
                val transferBase = if (existing.type == TransactionType.TRANSFER) existing else incoming
                val other = if (existing.type == TransactionType.TRANSFER) incoming else existing
                val merged = mergeMetadata(existing, incoming).copy(
                    type = TransactionType.TRANSFER,
                    accountId = transferBase.accountId,
                    toAccountId = transferBase.toAccountId ?: other.accountId.takeIf { it != transferBase.accountId },
                    categoryId = null
                )
                return DedupDecision.MergeIntoExisting(
                    merged = merged,
                    reason = "Merged two-leg self-transfer within 3 minutes"
                )
            }
        }

        // 3. Inter-account transfer pairing (with or without transaction charge) across ANY two saved accounts within 5 minutes
        if (incoming.type == TransactionType.EXPENSE || incoming.type == TransactionType.INCOME) {
            val nearbyWindow = candidates
                .filter { existing ->
                    existing.id != incoming.id &&
                        existing.accountId != incoming.accountId &&
                        abs(existing.timestamp - incoming.timestamp) <= TRANSFER_PAIR_WINDOW_MS &&
                        ((existing.type == TransactionType.EXPENSE && incoming.type == TransactionType.INCOME) ||
                            (existing.type == TransactionType.INCOME && incoming.type == TransactionType.EXPENSE))
                }
                .sortedBy { abs(it.timestamp - incoming.timestamp) }

            for (existing in nearbyWindow) {
                val debitTx = if (existing.type == TransactionType.EXPENSE) existing else incoming
                val creditTx = if (existing.type == TransactionType.INCOME) existing else incoming
                val feePaisa = debitTx.amountPaisa - creditTx.amountPaisa

                if (isValidTransferFee(transferAmountPaisa = creditTx.amountPaisa, feePaisa = feePaisa)) {
                    val mergedNotes = combineNotes(debitTx.note, creditTx.note)
                    val mergedTransfer = mergeMetadata(existing = existing, incoming = incoming).copy(
                        id = existing.id,
                        timestamp = minOf(debitTx.timestamp, creditTx.timestamp),
                        type = TransactionType.TRANSFER,
                        amountPaisa = creditTx.amountPaisa,
                        accountId = debitTx.accountId,
                        toAccountId = creditTx.accountId,
                        categoryId = null,
                        counterparty = pickTransferLabel(debitTx, creditTx),
                        note = mergedNotes,
                        status = if (existing.status == incoming.status) existing.status else existing.status,
                        updatedAt = System.currentTimeMillis()
                    )

                    val feeTx = if (feePaisa > 0L) {
                        val feeRef = debitTx.referenceId.takeIf { it.isNotBlank() }?.let { "$it-FEE" } ?: ""
                        TransactionEntity(
                            id = UUID.randomUUID().toString(),
                            timestamp = debitTx.timestamp,
                            type = TransactionType.EXPENSE,
                            amountPaisa = feePaisa,
                            accountId = debitTx.accountId,
                            toAccountId = null,
                            categoryId = DefaultSeedData.CAT_FEES_ID,
                            counterparty = "Transfer Fee",
                            paymentMethod = debitTx.paymentMethod.ifBlank { "Bank Transfer" },
                            note = buildString {
                                append("Transaction charge on inter-account transfer")
                                if (mergedNotes.isNotBlank()) append(" · $mergedNotes")
                            },
                            source = debitTx.source,
                            status = mergedTransfer.status,
                            referenceId = feeRef,
                            rawText = debitTx.rawText
                        )
                    } else {
                        null
                    }

                    return DedupDecision.PairAsTransfer(
                        transferTx = mergedTransfer,
                        feeExpenseTx = feeTx,
                        replacedIds = listOf(existing.id, incoming.id).distinct(),
                        reason = if (feePaisa > 0L) {
                            "Paired inter-account transfer with Rs. ${feePaisa / 100.0} fee"
                        } else {
                            "Paired inter-account transfer between saved accounts"
                        }
                    )
                }
            }
        }

        return DedupDecision.InsertNew
    }

    internal fun isValidTransferFee(transferAmountPaisa: Long, feePaisa: Long): Boolean {
        if (transferAmountPaisa <= 0L) return false
        if (feePaisa == 0L) return true
        if (feePaisa < 0L || feePaisa > MAX_TRANSFER_FEE_PAISA) return false
        val maxRelative = (transferAmountPaisa * 5L / 100L).coerceAtLeast(2_500L) // 5% or Rs. 25
        return feePaisa <= maxRelative
    }

    private fun pickTransferLabel(debitTx: TransactionEntity, creditTx: TransactionEntity): String {
        val method = debitTx.paymentMethod.ifBlank { creditTx.paymentMethod }
        return when {
            method.equals("ConnectIPS", ignoreCase = true) -> "ConnectIPS Transfer"
            method.equals("Fonepay", ignoreCase = true) -> "Fonepay Transfer"
            else -> "Account Transfer"
        }
    }

    private fun combineNotes(a: String, b: String): String {
        val first = a.trim()
        val second = b.trim()
        return when {
            first.isEmpty() -> second
            second.isEmpty() -> first
            first.equals(second, ignoreCase = true) -> first
            first.contains(second, ignoreCase = true) -> first
            second.contains(first, ignoreCase = true) -> second
            else -> "$first · $second".take(100)
        }
    }

    private fun mergeMetadata(
        existing: TransactionEntity,
        incoming: TransactionEntity
    ): TransactionEntity {
        val bestRef = existing.referenceId.ifBlank { incoming.referenceId }
        val bestCounterparty = when {
            existing.counterparty.isBlank() -> incoming.counterparty
            incoming.counterparty.length > existing.counterparty.length &&
                !existing.counterparty.contains("ATM", ignoreCase = true) -> incoming.counterparty
            else -> existing.counterparty
        }
        val bestRaw = if (incoming.rawText.length > existing.rawText.length) incoming.rawText else existing.rawText
        val bestMethod = existing.paymentMethod.ifBlank { incoming.paymentMethod }
        val bestToAccount = existing.toAccountId ?: incoming.toAccountId
        val bestNote = combineNotes(existing.note, incoming.note)

        return existing.copy(
            referenceId = bestRef,
            counterparty = bestCounterparty,
            note = bestNote,
            rawText = bestRaw,
            paymentMethod = bestMethod,
            toAccountId = bestToAccount,
            updatedAt = System.currentTimeMillis()
        )
    }
}
