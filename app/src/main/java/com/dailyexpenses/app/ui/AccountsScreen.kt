package com.dailyexpenses.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dailyexpenses.app.data.Txn

@Composable
fun AccountsScreen(all: List<Txn>, onOpen: (Txn) -> Unit, contentPadding: PaddingValues) {
    val accounts = remember(all) { all.accounts() }
    val withBalance = accounts.filter { it.balance != null }

    LazyColumn(contentPadding = contentPadding, modifier = Modifier.padding(horizontal = 16.dp)) {
        item {
            Card(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(Modifier.padding(18.dp)) {
                    Text("Total balance", style = MaterialTheme.typography.labelLarge)
                    Text(
                        formatMoney(withBalance.sumOf { it.balance ?: 0.0 }),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "Latest balance reported by SMS across ${withBalance.size} account(s)",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (accounts.isEmpty()) {
                EmptyState("No accounts yet", "Accounts and cards appear once a bank SMS mentions them.")
            }
        }
        items(accounts, key = { it.key }) { a ->
            OutlinedCard(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(a.bank, style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (a.account != null) "A/c or card ${masked(a.account)}" else "Account not specified",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                a.balance?.let(::formatMoney) ?: "—",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                a.balanceAt?.let { "as of ${formatDateTime(it)}" } ?: "Balance not in SMS",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row {
                        Text("This month  ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("+${formatMoney(a.monthIn)}", style = MaterialTheme.typography.bodySmall, color = incomeColor)
                        Text("   −${formatMoney(a.monthOut)}", style = MaterialTheme.typography.bodySmall, color = expenseColor)
                    }
                    if (a.recent.isNotEmpty()) {
                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        a.recent.forEach { TxnRow(it, onClick = { onOpen(it) }) }
                    }
                }
            }
        }
    }
}
