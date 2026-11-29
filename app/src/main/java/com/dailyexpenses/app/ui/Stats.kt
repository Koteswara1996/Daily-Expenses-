package com.dailyexpenses.app.ui

import com.dailyexpenses.app.data.Txn
import com.dailyexpenses.app.data.accountKey
import com.dailyexpenses.app.data.isSpend
import com.dailyexpenses.app.data.localDate
import com.dailyexpenses.app.sms.TxnType
import java.time.LocalDate
import java.time.YearMonth

val ALL_CATEGORIES = listOf(
    "Food & Dining", "Groceries", "Shopping", "Transport", "Fuel", "Utilities", "Phone & Internet",
    "Subscriptions", "Health", "EMI & Loans", "Insurance", "Rent", "Education", "Entertainment",
    "Investments", "Credit Card Bill", "Cash Withdrawal", "Bills", "Transfers", "Other",
    "Salary", "Refund", "Cashback", "Interest", "Income",
)

data class MonthSummary(val received: Double, val spent: Double, val billsPaid: Double) {
    val net: Double get() = received - spent
}

fun List<Txn>.inMonth(month: YearMonth): List<Txn> = filter { YearMonth.from(it.localDate()) == month }

fun List<Txn>.summary(): MonthSummary {
    var received = 0.0; var spent = 0.0; var bills = 0.0
    for (t in this) {
        val a = t.amount ?: continue
        when (t.type) {
            TxnType.CREDIT -> received += a
            TxnType.DEBIT -> spent += a
            TxnType.BILL_PAYMENT -> { spent += a; bills += a }
            else -> Unit
        }
    }
    return MonthSummary(received, spent, bills)
}

fun List<Txn>.spendByCategory(): List<Pair<String, Double>> =
    filter { it.isSpend && it.amount != null }
        .groupBy { it.category }
        .map { (cat, list) -> cat to list.sumOf { it.amount ?: 0.0 } }
        .sortedByDescending { it.second }

data class AccountInfo(
    val key: String,
    val bank: String,
    val account: String?,
    val balance: Double?,
    val balanceAt: Long?,
    val lastActivity: Long,
    val monthIn: Double,
    val monthOut: Double,
    val recent: List<Txn>,
)

/** One entry per bank account / card seen in SMS, with its most recently reported balance. */
fun List<Txn>.accounts(month: YearMonth = YearMonth.now()): List<AccountInfo> =
    filter { it.account != null || it.balance != null }
        .groupBy { it.accountKey }
        .map { (key, list) ->
            val sorted = list.sortedByDescending { it.timestamp }
            val withBal = sorted.firstOrNull { it.balance != null }
            val thisMonth = sorted.inMonth(month)
            AccountInfo(
                key = key,
                bank = sorted.first().bank,
                account = sorted.first().account,
                balance = withBal?.balance,
                balanceAt = withBal?.timestamp,
                lastActivity = sorted.first().timestamp,
                monthIn = thisMonth.filter { it.type == TxnType.CREDIT }.sumOf { it.amount ?: 0.0 },
                monthOut = thisMonth.filter { it.isSpend }.sumOf { it.amount ?: 0.0 },
                recent = sorted.filter { it.type != TxnType.BALANCE }.take(3),
            )
        }
        .sortedWith(compareByDescending<AccountInfo> { it.balance != null }.thenByDescending { it.lastActivity })

private const val DAY_MS = 24L * 60 * 60 * 1000

fun Txn.dueDate(): LocalDate? = dueEpochDay?.let(LocalDate::ofEpochDay)

/**
 * A bill reminder counts as paid when the user marked it, or when a bill-payment SMS
 * for the same card / account / biller arrived after the reminder and near its due date.
 */
fun Txn.isPaid(all: List<Txn>): Boolean {
    if (type != TxnType.BILL_DUE) return true
    if (markedPaid) return true
    val due = dueDate()
    val windowEnd = (due?.plusDays(20)?.toEpochDay()?.times(DAY_MS)) ?: (timestamp + 45 * DAY_MS)
    return all.any { p ->
        p.type == TxnType.BILL_PAYMENT && p.timestamp > timestamp && p.timestamp <= windowEnd &&
            ((p.account != null && p.account == account && p.bank == bank) ||
                (p.merchant != null && merchant != null && p.merchant.equals(merchant, ignoreCase = true)))
    }
}

/** Unpaid bill reminders that are still relevant (not long expired), soonest first. */
fun List<Txn>.pendingBills(today: LocalDate = LocalDate.now()): List<Txn> =
    filter { it.type == TxnType.BILL_DUE && !it.isPaid(this) }
        .filter { t ->
            val due = t.dueDate()
            if (due != null) !due.isBefore(today.minusDays(30))
            else t.localDate().isAfter(today.minusDays(45))
        }
        .sortedBy { it.dueDate() ?: it.localDate().plusDays(15) }
