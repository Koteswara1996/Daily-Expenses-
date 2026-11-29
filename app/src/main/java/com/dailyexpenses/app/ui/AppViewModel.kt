package com.dailyexpenses.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dailyexpenses.app.DailyExpensesApp
import com.dailyexpenses.app.data.Txn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as DailyExpensesApp).repository

    /** Null until the database has been read for the first time. */
    val transactions: StateFlow<List<Txn>?> = repo.transactions
        .map<List<Txn>, List<Txn>?> { it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun sync(full: Boolean, announce: Boolean = false) = runSync(announce) { repo.importInbox(full) }

    fun resetAndReimport() = runSync(announce = true) { repo.resetAndReimport() }

    private fun runSync(announce: Boolean, block: suspend () -> Int) {
        if (_syncing.value) return
        _syncing.value = true
        viewModelScope.launch {
            try {
                val added = block()
                if (announce || added > 0) {
                    _message.value = if (added == 0) "No new transactions found" else "Added $added new entries from SMS"
                }
            } catch (e: SecurityException) {
                _message.value = "SMS permission is required to read messages"
            } catch (e: Exception) {
                _message.value = "Could not read messages: ${e.message}"
            } finally {
                _syncing.value = false
            }
        }
    }

    fun setCategory(txn: Txn, category: String) = viewModelScope.launch { repo.setCategory(txn.id, category) }

    fun setMarkedPaid(txn: Txn, paid: Boolean) = viewModelScope.launch { repo.setMarkedPaid(txn.id, paid) }

    fun remove(txn: Txn) = viewModelScope.launch {
        repo.remove(txn)
        _message.value = "Removed. It won't be imported again."
    }

    fun messageShown() { _message.value = null }
}
