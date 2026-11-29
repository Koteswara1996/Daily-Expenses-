package com.dailyexpenses.app.sms

import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What kind of financial message an SMS is. */
enum class TxnType { DEBIT, CREDIT, BILL_PAYMENT, BILL_DUE, BALANCE }

/** Structured data pulled out of one bank / wallet / biller SMS. */
data class ParsedSms(
    val type: TxnType,
    /** Transaction or bill amount. Null only for [TxnType.BALANCE]. */
    val amount: Double?,
    /** Account balance mentioned in the message, if any. */
    val balance: Double?,
    /** Last digits of the account / card, e.g. "1234". */
    val account: String?,
    val bank: String,
    val merchant: String?,
    val category: String,
    /** UPI, Card, ATM, NEFT, IMPS, RTGS, NetBanking, AutoPay. */
    val mode: String?,
    val dueDate: LocalDate?,
    /** Normalised sender code, e.g. "HDFCBK". */
    val senderCode: String,
    /** Stable key so the same SMS is never stored twice. */
    val dedupKey: String,
)

/**
 * Rule-based parser for Indian bank, card, UPI-app and biller SMS.
 *
 * Pure Kotlin (no Android APIs) so it can be unit-tested on the JVM.
 */
object SmsParser {

    private val IC = setOf(RegexOption.IGNORE_CASE)

    private const val NUM = """([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    private const val CUR = """(?:rs\.?|inr|₹)"""

    private val amountRegex = Regex("""$CUR\s*$NUM""", IC)
    // SBI style without a currency symbol: "debited by 120.0", "credited with 500"
    private val bareAmountRegex = Regex("""\b(?:debited|credited)\s+(?:by|with|for)\s+$NUM""", IC)
    private val balanceRegex = Regex(
        """\b(?:avl|avbl|available|avail|clr|clear|total|ledger)?\.?\s*bal(?:ance)?\b.{0,40}?$CUR\s*:?\s*(-?[0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        IC,
    )

    private val otpRegex = Regex("""\b(otp|one[\s-]time\s+password|verification\s+code|security\s+code)\b""", IC)
    private val promoRegex = Regex(
        """\b(pre-?approved|offers?|congratulations|apply now|eligible for|upto|up to|lucky|voucher|discount|sale|win|loan of)\b|%\s*off""",
        IC,
    )
    private val failedRegex = Regex("""\b(failed|declined|unsuccessful|rejected|could not be|not processed)\b""", IC)
    private val requestRegex = Regex("""\b(has requested|requested money|collect request|request of)\b""", IC)

    private val futureRegex = Regex(
        """\b(will be (?:auto[\s-]?)?debited|to be debited|will be deducted|is scheduled|scheduled (?:for|on))\b""",
        IC,
    )
    private val dueRegex = Regex("""\b(due|payable|pay by|overdue|min(?:imum)?\.?\s*(?:amt|amount))\b""", IC)

    private val debitRegex = Regex(
        """\b(debited|spent|withdrawn|paid|sent|purchase[d]?|deducted|transferred|txn of|transaction of|debit of|charged)\b""",
        IC,
    )
    private val creditRegex = Regex("""\b(credited|received|deposited|refund(?:ed)?|reversed|cashback)\b""", IC)
    private val strongVerbRegex = Regex("""\b(debited|credited|spent|withdrawn|deducted|deposited|refunded)\b""", IC)
    private val successRegex = Regex("""\b(successful(?:ly)?|success|done|completed)\b""", IC)

    private val billContextRegex = Regex(
        """\b(bill|recharge|electricity|emi|premium|broadband|postpaid|prepaid|dth|gas|water|insurance|autopay|mandate|subscription|fastag|bbps|loan)\b""",
        IC,
    )
    private val cardBillPaidRegex = Regex(
        """(payment of .{0,40}(received|successful))|(received .{0,30}payment)|(thank you for (your )?payment)|(payment .{0,30}towards .{0,30}card)""",
        IC,
    )
    private val cardDueRegex = Regex("""\b(statement|total (?:amt|amount) due|amount due|amt due|min(?:imum)? due)\b""", IC)

    private val accountRegex = Regex(
        """\b(?:a/?c|acct|account|card|ac)\b[^0-9a-z]{0,6}(?:no\.?|number|ending(?:\s+(?:with|in))?)?[\s:.\-]*[x*#]*\s*([0-9]{3,6})\b""",
        IC,
    )
    private val maskedRegex = Regex("""[x*]{2,}\s*([0-9]{3,6})\b""", IC)

    private const val STOP =
        """(?:on|via|using|ref\w*|upi\w*|txn\w*|dated|avl\w*|avbl|bal\w*|is|has|and|thru|through|info|imps|neft|rtgs|at|with|for|from|to|by|-)"""
    private const val NAME = """([A-Za-z0-9][A-Za-z0-9 &'._@*/-]{1,40}?)"""
    private const val END = """(?=\s+$STOP\b|[.,;:(]|\s*$)"""
    private const val NOT_SELF = """(?!a/?c\b|your\b|ac\b|card\b|the\b|account\b|rs\b|inr\b)"""

    private val upiPathRegex = Regex("""UPI/(?:P2[AM]|DR|CR)/\d+/([A-Za-z0-9 .&_-]{2,30})""", IC)
    private val vpaRegex = Regex("""\bvpa\s*:?\s*([\w.\-]+@[\w.\-]+)""", IC)
    private val atRegex = Regex("""\b(?:at|@)\s+$NOT_SELF$NAME$END""", IC)
    private val toRegex = Regex("""\b(?:to|towards|paid to|sent to|trf to|transfer to|for)\s+$NOT_SELF$NAME$END""", IC)
    private val fromRegex = Regex("""\bfrom\s+$NOT_SELF$NAME$END""", IC)
    private val byRegex = Regex("""\bby\s+$NOT_SELF$NAME$END""", IC)
    private val creditedNameRegex = Regex("""[;.]\s*([A-Za-z][A-Za-z0-9 .&_-]{1,40}?)\s+credited\b""", IC)
    private val infoRegex = Regex("""\binfo[:\s-]+([A-Za-z0-9 &'._@/*-]{2,40}?)(?=[.,;]|\s+(?:avl|bal|on)\b|\s*$)""", IC)

    private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val numericDateRegex = Regex("""\b(\d{1,2})[-/.](\d{1,2})[-/.](\d{2,4})\b""")
    private val textDateRegex = Regex(
        """\b(\d{1,2})(?:st|nd|rd|th)?[-/ ]?(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*[-/ ,]*(\d{4}|\d{2})?\b""",
        IC,
    )
    private val monthFirstDateRegex = Regex(
        """\b(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\s+(\d{1,2}),?\s+(\d{4})\b""",
        IC,
    )

    private val banks = listOf(
        "HDFC" to "HDFC Bank", "ICICI" to "ICICI Bank", "AXIS" to "Axis Bank", "KOTAK" to "Kotak Bank",
        "KOTK" to "Kotak Bank", "UBOI" to "Union Bank", "UNION" to "Union Bank", "SBI" to "SBI",
        "PNB" to "PNB", "BARODA" to "Bank of Baroda", "BOB" to "Bank of Baroda", "CANARA" to "Canara Bank",
        "CANBNK" to "Canara Bank", "IDFC" to "IDFC First Bank", "INDUS" to "IndusInd Bank",
        "YESBNK" to "Yes Bank", "YESBANK" to "Yes Bank", "FEDBNK" to "Federal Bank", "FEDERAL" to "Federal Bank",
        "IDBI" to "IDBI Bank", "CENTBK" to "Central Bank", "INDBNK" to "Indian Bank", "IOB" to "Indian Overseas Bank",
        "BOI" to "Bank of India", "AUBANK" to "AU Bank", "RBL" to "RBL Bank", "PAYTM" to "Paytm",
        "PHONEPE" to "PhonePe", "GPAY" to "Google Pay", "AMAZON" to "Amazon Pay", "AIRBNK" to "Airtel Payments Bank",
        "JUPITER" to "Jupiter", "SCBANK" to "Standard Chartered", "HSBC" to "HSBC", "CITI" to "Citi",
        "DBS" to "DBS Bank", "BANDHAN" to "Bandhan Bank", "KVB" to "Karur Vysya Bank", "SIB" to "South Indian Bank",
        "UCO" to "UCO Bank", "SLICE" to "Slice", "ONECARD" to "OneCard",
    )

    private val expenseCategories = listOf(
        "Food & Dining" to listOf("swiggy", "zomato", "restaurant", "cafe", "dominos", "pizza", "kfc", "mcdonald", "starbucks", "eatsure", "hotel"),
        "Groceries" to listOf("bigbasket", "blinkit", "zepto", "dmart", "grocer", "jiomart", "instamart", "reliance fresh", "more retail", "supermarket"),
        "Shopping" to listOf("amazon", "flipkart", "myntra", "ajio", "meesho", "nykaa", "tata cliq", "croma", "reliance digital", "decathlon"),
        "Transport" to listOf("uber", "ola", "rapido", "irctc", "metro", "redbus", "railway", "indigo", "air india", "makemytrip", "fastag"),
        "Fuel" to listOf("petrol", "fuel", "hpcl", "bpcl", "iocl", "indian oil", "bharat petroleum", "shell"),
        "Utilities" to listOf("electricity", "bescom", "tneb", "msedcl", "tata power", "adani", "water", "gas", "lpg", "indane", "bharat gas", "cesc", "apspdcl", "tsspdcl"),
        "Phone & Internet" to listOf("airtel", "jio", "vodafone", "vi", "bsnl", "recharge", "broadband", "act fibernet", "postpaid", "prepaid", "dth", "tata play"),
        "Subscriptions" to listOf("netflix", "spotify", "hotstar", "prime video", "youtube", "apple.com", "google play", "zee5", "sonyliv", "subscription"),
        "Health" to listOf("pharmacy", "apollo", "medplus", "hospital", "clinic", "1mg", "netmeds", "pharmeasy", "diagnostic"),
        "EMI & Loans" to listOf("emi", "loan", "nach", "bajaj fin"),
        "Insurance" to listOf("insurance", "premium", "lic"),
        "Rent" to listOf("rent", "nobroker", "housing"),
        "Education" to listOf("school", "college", "tuition", "fees", "udemy", "coursera", "byju"),
        "Entertainment" to listOf("bookmyshow", "pvr", "inox", "movie", "steam", "playstation"),
        "Investments" to listOf("zerodha", "groww", "mutual fund", "sip", "upstox", "nps", "ppf", "angel one"),
        "Credit Card Bill" to listOf("credit card", "card payment", "cc payment"),
        "Cash Withdrawal" to listOf("atm", "cash withdrawal", "withdrawn"),
    ).map { (name, keys) -> name to Regex("""\b(?:""" + keys.joinToString("|") { Regex.escape(it) } + """)\b""", IC) }

    fun parse(sender: String, body: String, timestamp: Long, zone: ZoneId = ZoneId.systemDefault()): ParsedSms? {
        val text = body.replace('\n', ' ').replace(Regex("""\s+"""), " ").trim()
        if (text.isEmpty()) return null
        // Personal messages come from phone numbers; banks use alphanumeric sender IDs.
        if (sender.none { it.isLetter() }) return null

        val lower = text.lowercase()
        val withoutFuture = futureRegex.replace(lower, " ")
        val hasPastVerb = debitRegex.containsMatchIn(withoutFuture) || creditRegex.containsMatchIn(withoutFuture)

        if (otpRegex.containsMatchIn(lower) && !strongVerbRegex.containsMatchIn(withoutFuture)) return null
        if (promoRegex.containsMatchIn(lower) && !hasPastVerb) return null
        if (requestRegex.containsMatchIn(lower)) return null
        if (failedRegex.containsMatchIn(lower) && !Regex("""\b(credited|refund|reversed)\b""").containsMatchIn(lower)) return null

        val balanceMatch = balanceRegex.find(text)
        val balance = balanceMatch?.groupValues?.get(1)?.let(::toAmount)
        val amount = findAmount(text, balanceMatch?.range)

        val firstDebit = debitRegex.find(withoutFuture)?.range?.first ?: Int.MAX_VALUE
        val firstCredit = creditRegex.find(withoutFuture)?.range?.first ?: Int.MAX_VALUE
        val isDebit = firstDebit < firstCredit
        val isCredit = firstCredit < firstDebit
        val billContext = billContextRegex.containsMatchIn(lower)

        val type: TxnType = when {
            // Upcoming bills / statements / auto-debit reminders
            (futureRegex.containsMatchIn(lower) || dueRegex.containsMatchIn(lower) || cardDueRegex.containsMatchIn(lower)) &&
                !hasPastVerb && !successRegex.containsMatchIn(lower) && amount != null -> TxnType.BILL_DUE
            // Credit-card bill paid, "payment of Rs X received towards your card"
            cardBillPaidRegex.containsMatchIn(lower) && amount != null &&
                (lower.contains("card") || billContext) -> TxnType.BILL_PAYMENT
            billContext && amount != null && (isDebit || successRegex.containsMatchIn(lower)) -> TxnType.BILL_PAYMENT
            isDebit && amount != null -> TxnType.DEBIT
            isCredit && amount != null -> TxnType.CREDIT
            balance != null -> TxnType.BALANCE
            else -> return null
        }

        val senderCode = senderCode(sender)
        val bank = detectBank(senderCode, text)
        val merchant = if (type == TxnType.BALANCE) null else findMerchant(text, type)
        val mode = detectMode(lower)
        val category = categorize(type, merchant, lower)
        val smsDate = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
        val dueDate = if (type == TxnType.BILL_DUE) findDueDate(text, smsDate) else null

        return ParsedSms(
            type = type,
            amount = if (type == TxnType.BALANCE) null else amount,
            balance = balance,
            account = findAccount(text),
            bank = bank,
            merchant = merchant,
            category = category,
            mode = mode,
            dueDate = dueDate,
            senderCode = senderCode,
            dedupKey = dedupKey(senderCode, text),
        )
    }

    // ---------------------------------------------------------------- pieces

    private fun toAmount(raw: String): Double? = raw.replace(",", "").trimEnd('.').toDoubleOrNull()

    private fun findAmount(text: String, balanceRange: IntRange?): Double? {
        for (m in amountRegex.findAll(text)) {
            if (balanceRange != null && m.range.first in balanceRange) continue
            val v = toAmount(m.groupValues[1]) ?: continue
            if (v > 0) return v
        }
        return bareAmountRegex.find(text)?.groupValues?.get(1)?.let(::toAmount)?.takeIf { it > 0 }
    }

    fun senderCode(sender: String): String {
        val parts = sender.uppercase().split('-', ' ', '_').filter { it.isNotBlank() }
        return parts.maxByOrNull { it.length } ?: sender.uppercase()
    }

    private fun detectBank(code: String, text: String): String {
        banks.firstOrNull { code.contains(it.first) }?.let { return it.second }
        val upper = text.uppercase()
        banks.firstOrNull { (key, _) -> Regex("""\b$key\b""").containsMatchIn(upper) }?.let { return it.second }
        return code
    }

    private fun findAccount(text: String): String? {
        accountRegex.find(text)?.let { return it.groupValues[1] }
        return maskedRegex.find(text)?.groupValues?.get(1)
    }

    private fun detectMode(lower: String): String? = when {
        Regex("""\b(upi|vpa)\b""").containsMatchIn(lower) -> "UPI"
        Regex("""\b(atm|withdrawn|cash withdrawal)\b""").containsMatchIn(lower) -> "ATM"
        Regex("""\b(autopay|nach|mandate|ecs|si)\b""").containsMatchIn(lower) -> "AutoPay"
        lower.contains("neft") -> "NEFT"
        lower.contains("imps") -> "IMPS"
        lower.contains("rtgs") -> "RTGS"
        Regex("""\b(card|pos)\b""").containsMatchIn(lower) -> "Card"
        Regex("""net\s?banking""").containsMatchIn(lower) -> "NetBanking"
        else -> null
    }

    private fun findMerchant(text: String, type: TxnType): String? {
        upiPathRegex.find(text)?.let { cleanName(it.groupValues[1])?.let { n -> return n } }
        val order = when (type) {
            TxnType.CREDIT -> listOf(fromRegex, byRegex, vpaRegex, infoRegex)
            else -> listOf(atRegex, creditedNameRegex, toRegex, vpaRegex, infoRegex)
        }
        for (r in order) {
            for (m in r.findAll(text)) {
                cleanName(m.groupValues[1])?.let { return it }
            }
        }
        return null
    }

    private fun cleanName(raw: String): String? {
        val s = raw.trim().trim('.', '-', '/', '*', ' ').replace(Regex("""\s+"""), " ")
        if (s.length < 2) return null
        val l = s.lowercase()
        if (Regex("""^[\d.,:/\s-]+$""").matches(s)) return null
        if (Regex("""^(rs|inr|₹|a/?c|ac|your|card|account|the|you|us|bank|date|time|xx)\b""").containsMatchIn(l)) return null
        if (Regex("""^[x*]+\d+$""", IC).matches(s)) return null
        // Payment channels are not merchants ("by NEFT from ACME LTD").
        if (Regex("""^(neft|imps|rtgs|upi|atm|pos|ecs|nach|cash|net ?banking|cheque|chq|transfer)$""").matches(l)) return null
        if (Regex("""^\d{1,2}[-/ ]?(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)""").containsMatchIn(l)) return null
        return s.take(40)
    }

    private fun categorize(type: TxnType, merchant: String?, lower: String): String {
        val hay = (merchant?.lowercase().orEmpty()) + " " + lower
        return when (type) {
            TxnType.BALANCE -> "Balance"
            TxnType.CREDIT -> when {
                Regex("""\b(salary|sal)\b""").containsMatchIn(hay) -> "Salary"
                Regex("""\b(refund|reversed|reversal)\b""").containsMatchIn(hay) -> "Refund"
                hay.contains("cashback") -> "Cashback"
                hay.contains("interest") -> "Interest"
                Regex("""\b(dividend|redemption)\b""").containsMatchIn(hay) -> "Investments"
                else -> "Income"
            }
            else -> {
                // Card spends mention "credit card" but are not card-bill payments.
                val candidates = expenseCategories.filter { type != TxnType.DEBIT || it.first != "Credit Card Bill" }
                // Merchant name is the strongest signal; check it first.
                merchant?.let { m -> candidates.firstOrNull { it.second.containsMatchIn(m) }?.first }
                    ?: candidates.firstOrNull { it.second.containsMatchIn(lower) }?.first
                    ?: if (type == TxnType.DEBIT) "Other" else "Bills"
            }
        }
    }

    fun findDueDate(text: String, smsDate: LocalDate): LocalDate? {
        val lower = text.lowercase()
        val anchor = Regex("""\b(due|pay by|payable|debited on|on or before|before|by)\b""").find(lower)?.range?.first ?: 0

        data class Hit(val pos: Int, val date: LocalDate)
        val hits = mutableListOf<Hit>()

        fun year(raw: String?): Int? = when {
            raw.isNullOrEmpty() -> null
            raw.length == 2 -> 2000 + raw.toInt()
            else -> raw.toInt()
        }
        fun build(d: Int, m: Int, y: Int?): LocalDate? = runCatching {
            var date = LocalDate.of(y ?: smsDate.year, m, d)
            if (y == null && date.isBefore(smsDate.minusDays(30))) date = date.plusYears(1)
            date
        }.getOrNull()

        numericDateRegex.findAll(lower).forEach { m ->
            build(m.groupValues[1].toInt(), m.groupValues[2].toInt(), year(m.groupValues[3]))?.let { hits += Hit(m.range.first, it) }
        }
        textDateRegex.findAll(lower).forEach { m ->
            build(m.groupValues[1].toInt(), months.indexOf(m.groupValues[2].take(3)) + 1, year(m.groupValues[3]))
                ?.let { hits += Hit(m.range.first, it) }
        }
        monthFirstDateRegex.findAll(lower).forEach { m ->
            build(m.groupValues[2].toInt(), months.indexOf(m.groupValues[1].take(3)) + 1, year(m.groupValues[3]))
                ?.let { hits += Hit(m.range.first, it) }
        }
        if (hits.isEmpty()) return null
        return (hits.filter { it.pos >= anchor }.minByOrNull { it.pos } ?: hits.maxByOrNull { it.date })?.date
    }

    private fun dedupKey(senderCode: String, text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest("$senderCode|$text".toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }
}
