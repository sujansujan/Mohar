package com.mohar.app.data.parser

import com.mohar.app.data.db.CustomParserRuleEntity
import com.mohar.app.data.db.TransactionType
import com.mohar.app.util.CurrencyFormatter
import java.util.Locale

data class ParsedTransaction(
    val amountPaisa: Long,
    val type: TransactionType,
    val counterparty: String,
    val accountSource: String,
    val accountLast4: String = "",
    val toAccountHint: String? = null,
    val toAccountLast4: String = "",
    val paymentMethod: String = "",
    val referenceId: String = "",
    val remarks: String = "",
    val feePaisa: Long = 0L,
    val reportedBalancePaisa: Long? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val rawText: String,
    val parserName: String,
    val isSelfTransfer: Boolean = false
)

interface SmsNotificationParser {
    val name: String
    fun matches(sender: String, body: String): Boolean
    fun parse(sender: String, body: String, timestamp: Long): ParsedTransaction?
}

/**
 * Modular, 100% on-device regex parser registry tailored for Nepali digital wallets,
 * payment switches (Fonepay, ConnectIPS/NCHL, NepalPay), and major Nepali commercial banks.
 *
 * Accounts follow clean Bank / Khalti / eSewa / Cash routing (IME & Global IME route to Bank).
 */
object NepalParserRegistry {

    private val AMOUNT_REGEX = Regex(
        """(?i)(?:NPR|NRs\.?|Rs\.?|रू\.?|रु\.?)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )

    private val ALT_AMOUNT_REGEX = Regex(
        """(?i)(?:with\s+amount|amount(?:\s+of)?|debited(?:\s+by)?|credited(?:\s+by)?|paid|received|withdrawn|deposited|transferred|sent)\s*(?:NPR|NRs\.?|Rs\.?|रू\.?)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )

    private val FOREIGN_CURRENCY_REGEX = Regex(
        """(?i)\b(?:debited|credited|paid|spent|charged|withdrawn)\s+(?:by\s+)?(?:USD|EUR|GBP|AUD|CAD|SGD|AED|JPY)\s*[0-9]"""
    )

    private val REFERENCE_REGEX = Regex(
        """(?i)(?:Ref(?:erence)?\.?\s*(?:No\.?|ID|#)?|Txn\.?\s*(?:ID|No\.?|#)?|Trace\s*(?:No\.?|ID)?|Code|Voucher\s*No\.?|RRN|FonePay:(?:FPQR|IBFT))\s*[:#\-]?\s*([A-Za-z0-9\-_]{4,28})"""
    )

    private val LAST4_REGEX = Regex(
        """(?i)(?:A/?c|Acct|Account|Card)\s*(?:No\.?|#|:)?\s*(?:[X*#0-9\-]*?)(\d{3,4})\b"""
    )

    private val TO_ACCOUNT_LAST4_REGEX = Regex(
        """(?i)To\s+A/?c\s*(?:No\.?|#|:)?\s*(?:[X*#0-9\-]*?)(\d{3,4})\b"""
    )

    private val EXPLICIT_CHARGE_REGEX = Regex(
        """(?i)\b(?:charge|fee|commission)\s*[:=]\s*(?:NPR|NRs\.?|Rs\.?)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )

    private val REPORTED_BALANCE_REGEX = Regex(
        """(?i)\b(?:avail(?:able)?\.?\s*bal(?:ance)?|closing\s*bal(?:ance)?|current\s*bal(?:ance)?|new\s*bal(?:ance)?|bal(?:ance)?)\s*(?:is|:|=|-)?\s*(?:NPR|NRs\.?|Rs\.?|रू\.?)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )

    private val BALANCE_CUT_REGEX = Regex(
        """(?i)\b(?:avail(?:able)?\.?\s*bal|closing\s*bal|current\s*bal|balance|new\s*bal)\b"""
    )

    private val WHITESPACE_REGEX = Regex("""\s+""")

    private val REMARKS_REGEX = Regex(
        """(?i)\b(?:remarks?|rem|desc(?:ription)?)\s*[:\-]?\s*([^\n]+?)(?=\s+(?:charge\s*:|avail(?:able)?\.?\s*bal|ref\s*:|txn\s*:)|$)"""
    )

    private val FOR_FIELD_REGEX = Regex(
        """(?i)\bFor\s*:\s*([^\n]+?)(?=\s*(?:\.\s*Never|\.\s*Avail|\.\s*Ref|\.\s*Bal|$))"""
    )

    private val DEBIT_KEYWORDS = Regex(
        """(?i)\b(debited|debit|paid|sent|withdrawn|withdraw|purchase|purchased|payment\s+(?:of|to|made|successful)|transferred\s+to|deducted|dr\.?|spent|topup|top-up|recharge)\b"""
    )

    private val CREDIT_KEYWORDS = Regex(
        """(?i)\b(credited|credit|received|deposited|deposit|refund|refunded|cashback|loaded\s+(?:from|via|with)|cr\.?|added\s+to\s+your)\b"""
    )

    private val IGNORE_OTP_REGEX = Regex(
        """(?i)\b(otp|one[\s\-]time\s+password|verification\s+code|do\s+not\s+share|login\s+code|mpin|pin\s+reset)\b"""
    )

    // Self-transfer / wallet load / ATM withdrawal indicators
    private val ATM_WITHDRAWAL_REGEX = Regex(
        """(?i)\b(atm\s+(?:cash\s+)?withdrawal|withdrawn\s+at\s+atm|cash\s+withdrawal|atm\s+txn|atm\s+wdl|pos/atm\s+withdrawal)\b"""
    )

    private val WALLET_LOAD_TO_ESEWA_REGEX = Regex(
        """(?i)\b(load\s+esewa|esewa\s+load|loaded\s+(?:to|into)\s+esewa|fund\s+load\s+esewa|transfer\s+to\s+esewa)\b"""
    )

    private val WALLET_LOAD_TO_KHALTI_REGEX = Regex(
        """(?i)\b(load\s+khalti|khalti\s+load|loaded\s+(?:to|into)\s+khalti|transfer\s+to\s+khalti)\b"""
    )

    private val WALLET_LOADED_FROM_BANK_REGEX = Regex(
        """(?i)\b(loaded\s+(?:from|via)|wallet\s+loaded|load\s+successful|fund\s+loaded\s+from)\b"""
    )

    private val SELF_TRANSFER_REGEX = Regex(
        """(?i)\b(own\s+account|self\s+transfer|fonepay\s+transfer\s+to\s+(?:self|own)|internal\s+transfer|from\s+a/?c\s*:?\s*[#*X\d]+\s+to\s+a/?c)\b"""
    )

    private val CIPS_BY_REGEX = Regex(
        """(?i)by\s*:\s*CIPS/([^/\n]{2,48})(?:/([A-Za-z0-9]+))?"""
    )

    private val FONEPAY_BY_REGEX = Regex(
        """(?i)by\s*:\s*FonePay:(FPQR|IBFT):([A-Za-z0-9\-]+)"""
    )

    private val COUNTERPARTY_PATTERNS = listOf(
        // Explicit "paid to", "transferred to", "sent to", "payment [successful] to", "merchant:"
        Regex("""(?i)(?:paid\s+to|transferred\s+to|sent\s+to|payment\s+(?:successful\s+)?to|merchant\s*[:\-]|for\s+merchant)\s+([A-Za-z0-9&.,'()\-/ ]{2,48}?)(?=\s+(?:on|at|via|ref|txn|trace|using|from|with|has|is|was|were|of|for\s+npr|for\s+rs|npr|rs\.?|nrs\.?)\b|[.,;\n]|$)"""),
        // Everest Bank / bank "For: <counterparty>"
        Regex("""(?i)\bFor\s*:\s*([A-Za-z0-9&.,'()\-/ ]{2,48}?)(?=\s*(?:\.\s*Never|\.\s*Avail|\.\s*Ref|\.\s*Bal|$|\n))"""),
        // "... paid/payment [of] NPR 650.00 to <Merchant>"
        Regex("""(?i)(?:NPR|NRs\.?|Rs\.?|रू\.?|रु\.?)\s*[0-9][0-9,]*(?:\.[0-9]{1,2})?\s+to\s+([A-Za-z0-9&.,'()\-/ ]{2,48}?)(?=\s+(?:on|at|via|ref|txn|trace|using|from|with|has|is|was|were|of|in|into|npr|rs\.?|nrs\.?)\b|[.,;\n]|$)"""),
        // Explicit "received from", "sent by"
        Regex("""(?i)(?:received\s+from|sent\s+by)\s+([A-Za-z0-9&.,'()\-/ ]{2,48}?)(?=\s+(?:on|at|via|ref|txn|trace|using|to|with|has|is|was|were|in|into|npr|rs\.?|nrs\.?)\b|[.,;\n]|$)"""),
        Regex("""(?i)(?:credited\s+by|from)\s+(?!(?:NPR|NRs\.?|Rs\.?|रू|रु|A/?C)\b)([A-Za-z0-9&.,'()\-/ ]{2,48}?)(?=\s+(?:on|at|via|ref|txn|trace|using|to|with|has|is|was|were|in|into|npr|rs\.?|nrs\.?)\b|[.,;\n]|$)"""),
        Regex("""(?i)(?:remarks?\s*[:\-]|desc(?:ription)?\s*[:\-]|at\s+)([A-Za-z0-9&.,'()\-/ ]{2,48}?)(?=\s+(?:on|via|ref|txn|trace|charge|npr|rs\.?|nrs\.?)\b|[.,;\n]|$)""")
    )

    private data class ProviderSpec(
        val name: String,
        val accountLabel: String,
        val paymentMethod: String,
        val keywords: List<String>,
        val isWallet: Boolean = false
    )

    private val PROVIDERS: List<ProviderSpec> = listOf(
        // Digital Wallets & Payment Switches
        ProviderSpec("eSewa", "eSewa", "eSewa", listOf("esewa", "e-sewa", "com.f1soft.esewa"), isWallet = true),
        ProviderSpec("Khalti", "Khalti", "Khalti", listOf("khalti", "com.khalti"), isWallet = true),
        ProviderSpec("Fonepay", "Fonepay", "Fonepay", listOf("fonepay", "fone pay", "fonepay qr"), isWallet = false),
        ProviderSpec("ConnectIPS / NCHL", "ConnectIPS", "ConnectIPS", listOf("connectips", "connect ips", "nchl", "cips"), isWallet = false),
        ProviderSpec("NepalPay", "NepalPay", "NepalPay", listOf("nepalpay", "nepal pay", "npay"), isWallet = false),

        // Major Nepali Commercial Banks (IME / Global IME consolidated under Bank)
        ProviderSpec("Nabil Bank", "Nabil Bank", "Bank Transfer", listOf("nabil", "nbank", "com.nabilbank")),
        ProviderSpec("Global IME Bank", "Global IME Bank", "Bank Transfer", listOf("global ime", "globalime", "gbime", "gibl", "global smart", "ime pay", "imepay")),
        ProviderSpec("NIC Asia Bank", "NIC Asia Bank", "Bank Transfer", listOf("nic asia", "nicasia", "mobank")),
        ProviderSpec("Everest Bank", "Everest Bank", "Bank Transfer", listOf("everest bank", "ebl touch", "ebl")),
        ProviderSpec("Standard Chartered Nepal", "Standard Chartered", "Bank Transfer", listOf("standard chartered", "scb nepal", "sc nepal", "scb")),
        ProviderSpec("NIMB", "NIMB", "Bank Transfer", listOf("nimb", "nepal investment", "mega bank", "nibl")),
        ProviderSpec("Siddhartha Bank", "Siddhartha Bank", "Bank Transfer", listOf("siddhartha bank", "sbl", "bankxp")),
        ProviderSpec("Sanima Bank", "Sanima Bank", "Bank Transfer", listOf("sanima", "sajilo e-banking")),
        ProviderSpec("Kumari Bank", "Kumari Bank", "Bank Transfer", listOf("kumari bank", "kumari smart", "kbl")),
        ProviderSpec("Prabhu Bank", "Prabhu Bank", "Bank Transfer", listOf("prabhu bank", "prabhu digi", "pbl")),
        ProviderSpec("Himalayan Bank", "Himalayan Bank", "Bank Transfer", listOf("himalayan bank", "hbl", "hi-mb")),
        ProviderSpec("Laxmi Sunrise Bank", "Laxmi Sunrise Bank", "Bank Transfer", listOf("laxmi sunrise", "laxmi bank", "sunrise bank", "orange nxt", "lsbl"))
    )

    val builtInParsers: List<SmsNotificationParser> =
        PROVIDERS.map { spec -> ProviderRegexParser(spec) } + GenericNepalFallbackParser

    fun parse(
        sender: String,
        body: String,
        timestamp: Long = System.currentTimeMillis(),
        customRules: List<CustomParserRuleEntity> = emptyList()
    ): ParsedTransaction? {
        val normalizedBody = body.trim()
        if (normalizedBody.length < 8) return null
        if (FOREIGN_CURRENCY_REGEX.containsMatchIn(normalizedBody)) return null
        if (IGNORE_OTP_REGEX.containsMatchIn(normalizedBody) && !AMOUNT_REGEX.containsMatchIn(normalizedBody)) {
            return null
        }

        // 1. Evaluate enabled user custom regex rules first
        for (rule in customRules) {
            if (!rule.isEnabled) continue
            val parsed = parseWithCustomRule(rule, sender, normalizedBody, timestamp)
            if (parsed != null) return parsed
        }

        // 2. Prioritize sender's bank when sender explicitly identifies a bank
        val bankMatchesSender = PROVIDERS
            .filter { !it.isWallet && it.name != "Fonepay" && it.name != "ConnectIPS / NCHL" && it.name != "NepalPay" }
            .firstOrNull { spec ->
                val sLower = sender.lowercase(Locale.ENGLISH)
                spec.keywords.any { kw -> sLower.contains(kw) }
            }

        if (bankMatchesSender != null) {
            val bankResult = ProviderRegexParser(bankMatchesSender).parse(sender, normalizedBody, timestamp)
            if (bankResult != null) return bankResult
        }

        for (parser in builtInParsers) {
            if (parser.matches(sender, normalizedBody)) {
                val result = parser.parse(sender, normalizedBody, timestamp)
                if (result != null) return result
            }
        }
        return null
    }

    private fun parseWithCustomRule(
        rule: CustomParserRuleEntity,
        sender: String,
        body: String,
        timestamp: Long
    ): ParsedTransaction? {
        if (rule.senderFilter.isNotBlank()) {
            val haystack = "$sender $body".lowercase(Locale.ENGLISH)
            if (!haystack.contains(rule.senderFilter.trim().lowercase(Locale.ENGLISH))) {
                return null
            }
        }
        val regex = runCatching { Regex(rule.pattern, RegexOption.IGNORE_CASE) }.getOrNull() ?: return null
        val match = regex.find(body) ?: return null
        val amountStr = match.groupValues.drop(1).firstOrNull { it.isNotBlank() && it.any(Char::isDigit) }
            ?: extractAmountRaw(body)
            ?: return null
        val amountPaisa = CurrencyFormatter.parseRupeesStringToPaisa(amountStr) ?: return null
        if (amountPaisa <= 0L) return null

        val counterparty = match.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() }?.trim()
            ?: extractCounterparty(body)
        return ParsedTransaction(
            amountPaisa = amountPaisa,
            type = rule.transactionType,
            counterparty = counterparty,
            accountSource = rule.accountHint.ifBlank { sender.ifBlank { "Bank Account" } },
            accountLast4 = extractLast4(body),
            toAccountHint = detectToAccountHint(body, rule.accountHint),
            toAccountLast4 = extractToAccountLast4(body),
            paymentMethod = rule.accountHint.ifBlank { "Custom Rule" },
            referenceId = extractReferenceId(body),
            remarks = extractRemarks(body),
            feePaisa = extractExplicitChargePaisa(body),
            reportedBalancePaisa = extractReportedBalancePaisa(body),
            timestamp = timestamp,
            rawText = body,
            parserName = "Custom: ${rule.name}",
            isSelfTransfer = rule.transactionType == TransactionType.TRANSFER
        )
    }

    private class ProviderRegexParser(private val spec: ProviderSpec) : SmsNotificationParser {
        override val name: String = spec.name

        override fun matches(sender: String, body: String): Boolean {
            val combined = "$sender $body".lowercase(Locale.ENGLISH)
            return spec.keywords.any { combined.contains(it) }
        }

        override fun parse(sender: String, body: String, timestamp: Long): ParsedTransaction? {
            return parseCommon(
                parserName = spec.name,
                defaultAccount = spec.accountLabel,
                defaultMethod = detectPaymentMethod(body, spec.paymentMethod),
                body = body,
                timestamp = timestamp
            )
        }
    }

    private object GenericNepalFallbackParser : SmsNotificationParser {
        override val name: String = "Nepal Generic Parser"

        override fun matches(sender: String, body: String): Boolean {
            return AMOUNT_REGEX.containsMatchIn(body) &&
                (DEBIT_KEYWORDS.containsMatchIn(body) || CREDIT_KEYWORDS.containsMatchIn(body))
        }

        override fun parse(sender: String, body: String, timestamp: Long): ParsedTransaction? {
            return parseCommon(
                parserName = name,
                defaultAccount = sender.takeIf { it.isNotBlank() && it.length <= 24 } ?: "Bank Account",
                defaultMethod = detectPaymentMethod(body, "Bank Transfer"),
                body = body,
                timestamp = timestamp
            )
        }
    }

    private fun parseCommon(
        parserName: String,
        defaultAccount: String,
        defaultMethod: String,
        body: String,
        timestamp: Long
    ): ParsedTransaction? {
        val amountRaw = extractAmountRaw(body) ?: return null
        val amountPaisa = CurrencyFormatter.parseRupeesStringToPaisa(amountRaw) ?: return null
        if (amountPaisa <= 0L) return null

        val isAtm = ATM_WITHDRAWAL_REGEX.containsMatchIn(body)
        val isLoadEsewa = WALLET_LOAD_TO_ESEWA_REGEX.containsMatchIn(body)
        val isLoadKhalti = WALLET_LOAD_TO_KHALTI_REGEX.containsMatchIn(body)
        val isWalletLoadedFromBank = WALLET_LOADED_FROM_BANK_REGEX.containsMatchIn(body)
        val isExplicitSelfTransfer = SELF_TRANSFER_REGEX.containsMatchIn(body)

        val hasDebit = DEBIT_KEYWORDS.containsMatchIn(body)
        val hasCredit = CREDIT_KEYWORDS.containsMatchIn(body)

        var type: TransactionType
        var accountSource = defaultAccount
        var toAccountHint: String? = null
        var isSelfTransfer = false

        when {
            isAtm -> {
                type = TransactionType.TRANSFER
                toAccountHint = "Cash"
                isSelfTransfer = true
            }
            isLoadEsewa && defaultAccount != "eSewa" -> {
                type = TransactionType.TRANSFER
                toAccountHint = "eSewa"
                isSelfTransfer = true
            }
            isLoadKhalti && defaultAccount != "Khalti" -> {
                type = TransactionType.TRANSFER
                toAccountHint = "Khalti"
                isSelfTransfer = true
            }
            isWalletLoadedFromBank && (defaultAccount == "eSewa" || defaultAccount == "Khalti") -> {
                type = TransactionType.TRANSFER
                val detectedBank = detectMentionedBank(body) ?: "Bank Account"
                accountSource = detectedBank
                toAccountHint = defaultAccount
                isSelfTransfer = true
            }
            isExplicitSelfTransfer -> {
                type = TransactionType.TRANSFER
                toAccountHint = detectToAccountHint(body, defaultAccount)
                isSelfTransfer = true
            }
            hasDebit && !hasCredit -> type = TransactionType.EXPENSE
            hasCredit && !hasDebit -> type = TransactionType.INCOME
            hasDebit && hasCredit -> {
                val debitIdx = DEBIT_KEYWORDS.find(body)?.range?.first ?: Int.MAX_VALUE
                val creditIdx = CREDIT_KEYWORDS.find(body)?.range?.first ?: Int.MAX_VALUE
                type = if (debitIdx <= creditIdx) TransactionType.EXPENSE else TransactionType.INCOME
            }
            else -> return null
        }

        if (accountSource in setOf("Fonepay", "ConnectIPS", "NepalPay")) {
            val bank = detectMentionedBank(body)
            if (bank != null) {
                accountSource = bank
            }
        }

        val counterparty = when {
            isAtm -> "ATM Cash Withdrawal"
            isLoadEsewa -> "Load eSewa"
            isLoadKhalti -> "Load Khalti"
            isWalletLoadedFromBank -> "Wallet Load ($defaultAccount)"
            else -> extractCounterparty(body)
        }

        val remarks = extractRemarks(body)
        val toLast4 = extractToAccountLast4(body)

        return ParsedTransaction(
            amountPaisa = amountPaisa,
            type = type,
            counterparty = counterparty,
            accountSource = accountSource,
            accountLast4 = extractLast4(body),
            toAccountHint = toAccountHint,
            toAccountLast4 = toLast4,
            paymentMethod = if (isAtm) "ATM" else defaultMethod,
            referenceId = extractReferenceId(body),
            remarks = remarks,
            feePaisa = extractExplicitChargePaisa(body),
            reportedBalancePaisa = extractReportedBalancePaisa(body),
            timestamp = timestamp,
            rawText = body,
            parserName = parserName,
            isSelfTransfer = isSelfTransfer
        )
    }

    private fun extractAmountRaw(body: String): String? {
        val balCut = BALANCE_CUT_REGEX.find(body)?.range?.first
        val primarySegment = if (balCut != null && balCut > 10) body.substring(0, balCut) else body

        AMOUNT_REGEX.find(primarySegment)?.groupValues?.getOrNull(1)?.let { return it }
        ALT_AMOUNT_REGEX.find(primarySegment)?.groupValues?.getOrNull(1)?.let { return it }
        AMOUNT_REGEX.find(body)?.groupValues?.getOrNull(1)?.let { return it }
        return null
    }

    private fun extractReferenceId(body: String): String {
        return REFERENCE_REGEX.find(body)?.groupValues?.getOrNull(1)?.trim()?.trimEnd('.', ',', ';') ?: ""
    }

    private fun extractLast4(body: String): String {
        return LAST4_REGEX.find(body)?.groupValues?.getOrNull(1) ?: ""
    }

    private fun extractToAccountLast4(body: String): String {
        return TO_ACCOUNT_LAST4_REGEX.find(body)?.groupValues?.getOrNull(1) ?: ""
    }

    private fun extractExplicitChargePaisa(body: String): Long {
        val raw = EXPLICIT_CHARGE_REGEX.find(body)?.groupValues?.getOrNull(1) ?: return 0L
        return CurrencyFormatter.parseRupeesStringToPaisa(raw)?.takeIf { it > 0L } ?: 0L
    }

    internal fun extractReportedBalancePaisa(body: String): Long? {
        val raw = REPORTED_BALANCE_REGEX.find(body)?.groupValues?.getOrNull(1) ?: return null
        return CurrencyFormatter.parseRupeesStringToPaisa(raw)?.takeIf { it >= 0L }
    }

    /**
     * Extracts clean human remarks from Nepali bank & wallet SMS formats, e.g.:
     * - "remarks MOS/eSewa/9800000001/groceries" -> "groceries"
     * - "Remarks:MOS//Bills and Utilities charge:0" -> "Bills and Utilities"
     * - "For: 9800000001/AARAV SHARMA,rent/." -> "rent"
     * - "Remarks: Lunch with team" -> "Lunch with team"
     */
    internal fun extractRemarks(body: String): String {
        REMARKS_REGEX.find(body)?.groupValues?.getOrNull(1)?.trim()?.let { rawRem ->
            val cleaned = cleanMosRemark(rawRem)
            if (cleaned.isNotBlank()) return cleaned.take(80)
        }

        FOR_FIELD_REGEX.find(body)?.groupValues?.getOrNull(1)?.trim()?.let { rawFor ->
            val trimmed = rawFor.trim(' ', '/', '.', ',')
            // Pattern like "9800000001/NAME,rent" -> extract the comma-separated user remark ("rent")
            if (trimmed.contains(",")) {
                val afterComma = trimmed.substringAfterLast(',').trim(' ', '/', '.')
                if (afterComma.length >= 2) return afterComma.take(80)
            }
            // Otherwise keep clean descriptive "For:" text if it's not purely digits
            if (trimmed.length >= 2 && trimmed.any { it.isLetter() }) {
                return trimmed.take(80)
            }
        }
        return ""
    }

    private fun cleanMosRemark(raw: String): String {
        val trimmed = raw.trim(' ', '.', ',', ':', ';', '/')
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("MOS/", ignoreCase = true)) {
            val segments = trimmed.split('/')
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.equals("MOS", ignoreCase = true) }
            // Drop trailing "to" artifact if present (e.g. "NEA Payment to")
            val last = segments.lastOrNull()
                ?.removeSuffix(" to")
                ?.trim()
                .orEmpty()
            if (last.length >= 2 && last.any { it.isLetter() }) {
                return last
            }
            val meaningful = segments.lastOrNull { it.any { c -> c.isLetter() } }
            return meaningful.orEmpty()
        }
        return trimmed
    }

    private fun extractCounterparty(body: String): String {
        CIPS_BY_REGEX.find(body)?.groupValues?.getOrNull(1)?.trim()?.let { cipsTarget ->
            if (cipsTarget.length >= 2) return cipsTarget.take(48)
        }
        FONEPAY_BY_REGEX.find(body)?.groupValues?.getOrNull(1)?.uppercase(Locale.ENGLISH)?.let { fpType ->
            return if (fpType == "FPQR") "FonePay QR" else "FonePay IBFT"
        }

        for (pattern in COUNTERPARTY_PATTERNS) {
            val raw = pattern.find(body)?.groupValues?.getOrNull(1)?.trim()
            if (!raw.isNullOrBlank()) {
                val cleaned = raw
                    .replace(WHITESPACE_REGEX, " ")
                    .trim(' ', '.', ',', ':', '-', ';', '/')
                if (cleaned.length >= 2 && !cleaned.equals("your account", ignoreCase = true)) {
                    return cleaned.take(48)
                }
            }
        }
        return ""
    }

    private fun detectMentionedBank(body: String): String? {
        val lower = body.lowercase(Locale.ENGLISH)
        return PROVIDERS
            .filter { !it.isWallet && it.name !in setOf("Fonepay", "ConnectIPS / NCHL", "NepalPay") }
            .firstOrNull { spec -> spec.keywords.any { lower.contains(it) } }
            ?.accountLabel
    }

    private fun detectToAccountHint(body: String, fromAccount: String): String? {
        return when {
            ATM_WITHDRAWAL_REGEX.containsMatchIn(body) -> "Cash"
            WALLET_LOAD_TO_ESEWA_REGEX.containsMatchIn(body) -> "eSewa"
            WALLET_LOAD_TO_KHALTI_REGEX.containsMatchIn(body) -> "Khalti"
            fromAccount != "Bank Account" && body.contains("bank", ignoreCase = true) -> "Bank Account"
            else -> null
        }
    }

    private fun detectPaymentMethod(body: String, defaultMethod: String): String {
        val lower = body.lowercase(Locale.ENGLISH)
        return when {
            lower.contains("fonepay") -> "Fonepay"
            lower.contains("connectips") || lower.contains("nchl") || lower.contains("cips") -> "ConnectIPS"
            lower.contains("nepalpay") -> "NepalPay"
            lower.contains("esewa") -> "eSewa"
            lower.contains("khalti") -> "Khalti"
            lower.contains("atm") -> "ATM"
            lower.contains("pos") || lower.contains("card") -> "Card / POS"
            else -> defaultMethod
        }
    }
}
