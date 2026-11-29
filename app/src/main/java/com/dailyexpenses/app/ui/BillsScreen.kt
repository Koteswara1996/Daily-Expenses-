package com.dailyexpenses.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dailyexpenses.app.data.Txn
import com.dailyexpenses.app.data.title
import com.dailyexpenses.app.sms.TxnType
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillsScreen(
    all: List<Txn>,
    onOpen: (Txn) -> Unit,
    onMarkPaid: (Txn) -> Unit,
    contentPadding: PaddingValues,
) {
    val pending = remember(all) { all.pendingBills() }
    val paid = remember(all) { all.filter { it.type == TxnType.BILL_PAYMENT }.take(60) }
    val paidThisMonth = remember(paid) { paid.inMonth(YearMonth.now()).sumOf { it.amount ?: 0.0 } }

    LazyColumn(contentPadding = contentPadding, modifier = Modifier.padding(horizontal = 16.dp)) {
        item {
            SectionTitle("Due & upcoming")
            if (pending.isEmpty()) {
                Text(
                    "No pending bills. Bill reminders, credit-card statements and auto-debit alerts from SMS show up here.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    "Total due ${formatMoney(pending.sumOf { it.amount ?: 0.0 })}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
            }
        }
        items(pending, key = { "due-${it.id}" }) { b ->
            OutlinedCard(onClick = { onOpen(b) }, modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(b.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOf(b.category, "${b.bank} ${masked(b.account)}".trim()).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            b.amount?.let(::formatMoney).orEmpty(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            b.dueDate()?.let { "Due ${formatDate(it)}" } ?: "Due date not in SMS",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.width(8.dp))
                        DueBadge(b.dueDate())
                        Spacer(Modifier.weight(1f))
                        FilledTonalButton(onClick = { onMarkPaid(b) }) { Text("Mark paid") }
                    }
                }
            }
        }
        item {
            SectionTitle("Paid bills")
            Text(
                "Paid this month: ${formatMoney(paidThisMonth)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (paid.isEmpty()) {
                EmptyState("No bill payments yet", "Electricity, recharge, EMI, insurance and card-bill payments are detected from SMS.")
            }
        }
        items(paid, key = { "paid-${it.id}" }) { TxnRow(it, onClick = { onOpen(it) }) }
    }
}
