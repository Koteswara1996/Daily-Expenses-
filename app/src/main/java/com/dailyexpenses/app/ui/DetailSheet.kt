package com.dailyexpenses.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dailyexpenses.app.data.Txn
import com.dailyexpenses.app.sms.TxnType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailSheet(
    txn: Txn,
    paid: Boolean,
    onDismiss: () -> Unit,
    onCategory: (String) -> Unit,
    onMarkPaid: (Boolean) -> Unit,
    onRemove: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val label = when (txn.type) {
                TxnType.DEBIT -> "Money spent"
                TxnType.CREDIT -> "Money received"
                TxnType.BILL_PAYMENT -> "Bill payment"
                TxnType.BILL_DUE -> if (paid) "Bill reminder · paid" else "Bill reminder · unpaid"
                TxnType.BALANCE -> "Balance update"
            }
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            val value = if (txn.type == TxnType.BALANCE) txn.balance else txn.amount
            Text(
                value?.let(::formatMoney) ?: "—",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
            txn.merchant?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
            Spacer(Modifier.height(8.dp))

            DetailRow("Date", formatDateTime(txn.timestamp))
            DetailRow("Bank", txn.bank)
            txn.account?.let { DetailRow("Account / card", masked(it)) }
            txn.mode?.let { DetailRow("Paid via", it) }
            if (txn.type != TxnType.BALANCE) txn.balance?.let { DetailRow("Balance after", formatMoney(it)) }
            txn.dueDate()?.let { DetailRow("Due date", formatDate(it)) }

            if (txn.type != TxnType.BALANCE) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Category", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Box {
                        TextButton(onClick = { menuOpen = true }) { Text(txn.category + "  ▾") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            ALL_CATEGORIES.forEach { c ->
                                DropdownMenuItem(text = { Text(c) }, onClick = { menuOpen = false; onCategory(c) })
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            Text("Original SMS from ${txn.sender}", style = MaterialTheme.typography.labelMedium)
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                Text(txn.body, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
            }

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (txn.type == TxnType.BILL_DUE) {
                    FilledTonalButton(onClick = { onMarkPaid(!paid) }) { Text(if (paid) "Mark unpaid" else "Mark paid") }
                }
                OutlinedButton(onClick = { confirmRemove = true }) { Text("Not a transaction") }
            }
        }
    }

    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Remove this entry?") },
            text = { Text("It will be removed from your totals and won't be imported again from this SMS.") },
            confirmButton = { TextButton(onClick = { confirmRemove = false; onRemove() }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.Medium)
    }
}
