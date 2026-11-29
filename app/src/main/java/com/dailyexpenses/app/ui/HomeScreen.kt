package com.dailyexpenses.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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

@Composable
fun HomeScreen(
    all: List<Txn>,
    month: YearMonth,
    onMonthChange: (YearMonth) -> Unit,
    onOpen: (Txn) -> Unit,
    onSeeBills: () -> Unit,
    onSeeAccounts: () -> Unit,
    contentPadding: PaddingValues,
) {
    val monthTxns = remember(all, month) { all.inMonth(month) }
    val summary = remember(monthTxns) { monthTxns.summary() }
    val categories = remember(monthTxns) { monthTxns.spendByCategory() }
    val accounts = remember(all) { all.accounts().filter { it.balance != null } }
    val bills = remember(all) { all.pendingBills() }
    val recent = remember(monthTxns) { monthTxns.filter { it.type != TxnType.BALANCE }.take(8) }

    LazyColumn(contentPadding = contentPadding, modifier = Modifier.padding(horizontal = 16.dp)) {
        item { MonthSelector(month, onMonthChange, Modifier.padding(top = 4.dp)) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard("Received", summary.received, incomeColor, Modifier.weight(1f))
                    StatCard("Spent", summary.spent, expenseColor, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard("Bills paid", summary.billsPaid, MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                    StatCard(
                        "Net",
                        summary.net,
                        if (summary.net >= 0) incomeColor else expenseColor,
                        Modifier.weight(1f),
                    )
                }
            }
        }

        if (all.isEmpty()) {
            item {
                EmptyState(
                    "No financial SMS found yet",
                    "Bank debit/credit alerts, UPI payments, bill payments, bill reminders and balance messages " +
                        "will appear here automatically as soon as they arrive.",
                )
            }
            return@LazyColumn
        }

        if (accounts.isNotEmpty()) {
            item { SectionTitle("Account balances", action = { TextButton(onClick = onSeeAccounts) { Text("All") } }) }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(accounts, key = { it.key }) { a ->
                        Card(Modifier.width(180.dp)) {
                            Column(Modifier.padding(14.dp)) {
                                Text(
                                    "${a.bank} ${masked(a.account)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    formatMoney(a.balance ?: 0.0),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                                a.balanceAt?.let {
                                    Text(
                                        "as of ${formatDateTime(it)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (bills.isNotEmpty()) {
            item { SectionTitle("Upcoming bills", action = { TextButton(onClick = onSeeBills) { Text("All") } }) }
            item {
                OutlinedCard {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                        bills.take(4).forEach { b ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(b.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        b.dueDate()?.let { "Due ${formatDate(it)}" } ?: b.bank,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                DueBadge(b.dueDate())
                                Spacer(Modifier.width(10.dp))
                                Text(b.amount?.let(::formatMoney).orEmpty(), fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }

        item { SectionTitle("Where your money went") }
        if (categories.isEmpty()) {
            item { Text("No spending recorded this month.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            val max = categories.first().second
            items(categories.take(7), key = { "cat-" + it.first }) { (cat, value) ->
                Column(Modifier.padding(vertical = 6.dp)) {
                    Row {
                        Text(cat, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(formatMoney(value), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            "  ${(value / summary.spent * 100).toInt()}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { (value / max).toFloat() },
                        modifier = Modifier.fillMaxWidth(),
                        color = expenseColor,
                    )
                }
            }
        }

        item { SectionTitle("Recent this month") }
        if (recent.isEmpty()) {
            item { Text("Nothing yet this month.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(recent, key = { it.id }) { TxnRow(it, onClick = { onOpen(it) }) }
    }
}
