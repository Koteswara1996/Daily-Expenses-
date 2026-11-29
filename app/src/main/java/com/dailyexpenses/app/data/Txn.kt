package com.dailyexpenses.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.dailyexpenses.app.sms.ParsedSms
import com.dailyexpenses.app.sms.TxnType
import java.time.ZoneId

/** One financial SMS, stored after parsing. */
@Entity(
    tableName = "txns",
    indices = [Index(value = ["dedupKey"], unique = true), Index(value = ["timestamp"])],
)
data class Txn(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dedupKey: String,
    val type: TxnType,
    val amount: Double?,
    val balance: Double?,
    val account: String?,
    val bank: String,
    val merchant: String?,
    val category: String,
    val mode: String?,
    /** Due date as epoch day (LocalDate.toEpochDay), for bill reminders. */
    val dueEpochDay: Long?,
    /** When the SMS was received (epoch millis). */
    val timestamp: Long,
    val sender: String,
    val body: String,
    /** User marked a bill reminder as paid. */
    val markedPaid: Boolean = false,
) {
    companion object {
        fun from(p: ParsedSms, sender: String, body: String, timestamp: Long) = Txn(
            dedupKey = p.dedupKey,
            type = p.type,
            amount = p.amount,
            balance = p.balance,
            account = p.account,
            bank = p.bank,
            merchant = p.merchant,
            category = p.category,
            mode = p.mode,
            dueEpochDay = p.dueDate?.toEpochDay(),
            timestamp = timestamp,
            sender = sender,
            body = body,
        )
    }
}

fun Txn.localDate(zone: ZoneId = ZoneId.systemDefault()) =
    java.time.Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()

/** Groups messages from the same account at the same bank. */
val Txn.accountKey: String get() = "$bank|${account ?: "-"}"

val Txn.title: String get() = merchant ?: category

val Txn.isSpend: Boolean get() = type == TxnType.DEBIT || type == TxnType.BILL_PAYMENT
