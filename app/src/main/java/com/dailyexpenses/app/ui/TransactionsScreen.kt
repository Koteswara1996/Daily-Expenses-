package com.dailyexpenses.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dailyexpenses.app.data.Txn
import com.dailyexpenses.app.data.localDate
import com.dailyexpenses.app.sms.TxnType
import java.time.YearMonth

private enum class TxnFilter(val label: String, val types: Set<TxnType>) {
    ALL("All", TxnType.entries.toSet() - TxnType.BALANCE),
    SPENT("Spent", setOf(TxnType.DEBIT, TxnType.BILL_PAYMENT)),
    RECEIVED("Received", setOf(TxnType.CREDIT)),
    BILLS("Bills", setOf(TxnType.BILL_PAYMENT, TxnType.BILL_DUE)),
    BALANCE("Balance SMS", setOf(TxnType.BALANCE)),
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TransactionsScreen(all: List<Txn>, onOpen: (Txn) -> Unit, contentPadding: PaddingValues) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(TxnFilter.ALL) }
    var month by rememberSaveable { mutableStateOf<YearMonth?>(YearMonth.now()) }

    val rows = remember(all, query, filter, month) {
        val q = query.trim().lowercase()
        all.filter { t ->
            t.type in filter.types &&
                (month == null || YearMonth.from(t.localDate()) == month) &&
                (q.isEmpty() || listOfNotNull(t.merchant, t.category, t.bank, t.account, t.body)
                    .any { it.lowercase().contains(q) })
        }
    }
    val summary = remember(rows) { rows.summary() }
    val grouped = remember(rows) { rows.groupBy { it.localDate() } }

    LazyColumn(contentPadding = contentPadding) {
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    placeholder = { Text("Search merchant, bank, category…") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                        }
                    },
                    singleLine = true,
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TxnFilter.entries.forEach { f ->
                        FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (month != null) {
                        MonthSelector(month!!, { month = it })
                    } else {
                        Text("All time", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 12.dp))
                    }
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                        FilterChip(
                            selected = month == null,
                            onClick = { month = if (month == null) YearMonth.now() else null },
                            label = { Text("All time") },
                        )
                    }
                }
                Text(
                    "${rows.size} entries · In ${formatMoney(summary.received)} · Out ${formatMoney(summary.spent)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (rows.isEmpty()) {
            item { EmptyState("Nothing here", "Try another month, filter or search.") }
        }
        grouped.forEach { (date, list) ->
            stickyHeader(key = "h-$date") {
                Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        formatDayHeader(date),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            items(list, key = { it.id }) { t ->
                Column(Modifier.padding(horizontal = 12.dp)) { TxnRow(t, onClick = { onOpen(t) }, showDate = false) }
            }
        }
    }
}
