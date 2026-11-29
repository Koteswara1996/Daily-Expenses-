package com.dailyexpenses.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.content.Context
import com.dailyexpenses.app.BuildConfig
import com.dailyexpenses.app.DailyExpensesApp
import com.dailyexpenses.app.data.Txn
import com.dailyexpenses.app.update.UpdateChecker
import com.dailyexpenses.app.update.UpdateInfo
import com.dailyexpenses.app.update.UpdateInstaller
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the over-the-air update dialog should show. */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class NeedsPermission(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Float?) : UpdateState
    data object Installing : UpdateState
    data class Failed(val message: String) : UpdateState
}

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

    // ------------------------------------------------------------ OTA updates

    private val installer = UpdateInstaller(app)
    private val updatePrefs = app.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private var updateJob: Job? = null

    private val _update = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val update: StateFlow<UpdateState> = _update.asStateFlow()

    val versionName: String = BuildConfig.VERSION_NAME

    init {
        // Quiet check on launch, at most every 6 hours.
        val last = updatePrefs.getLong("last_check", 0L)
        if (System.currentTimeMillis() - last > 6 * 60 * 60 * 1000L) checkForUpdates(userInitiated = false)
    }

    fun checkForUpdates(userInitiated: Boolean) {
        if (!BuildConfig.UPDATES_ENABLED) {
            if (userInitiated) _message.value = "Updates work in release builds installed from GitHub Releases"
            return
        }
        val busy = _update.value
        if (busy is UpdateState.Checking || busy is UpdateState.Downloading || busy is UpdateState.Installing) return
        if (userInitiated) _update.value = UpdateState.Checking
        viewModelScope.launch {
            val result = runCatching { UpdateChecker.checkForUpdate() }
            updatePrefs.edit().putLong("last_check", System.currentTimeMillis()).apply()
            val info = result.getOrNull()
            _update.value = when {
                info != null -> UpdateState.Available(info)
                result.isFailure && userInitiated ->
                    UpdateState.Failed("Couldn't check for updates. Please check your internet connection.")
                else -> {
                    if (userInitiated) _message.value = "You're on the latest version ($versionName)"
                    UpdateState.Idle
                }
            }
        }
    }

    fun startUpdate(info: UpdateInfo) {
        if (!installer.canInstall()) {
            _update.value = UpdateState.NeedsPermission(info)
            return
        }
        updateJob?.cancel()
        _update.value = UpdateState.Downloading(info, 0f)
        updateJob = viewModelScope.launch {
            try {
                var lastPercent = -1
                val apk = installer.download(info) { p ->
                    val percent = p?.let { (it * 100).toInt() } ?: -2
                    if (percent != lastPercent) {
                        lastPercent = percent
                        _update.value = UpdateState.Downloading(info, p)
                    }
                }
                _update.value = UpdateState.Installing
                installer.install(apk)
                _update.value = UpdateState.Idle
                _message.value = "Confirm the update on the install screen"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _update.value = UpdateState.Failed(e.message ?: "Update failed")
            }
        }
    }

    fun permissionIntent() = installer.permissionIntent()

    /** Called when the app returns to the foreground, e.g. after granting "Install unknown apps". */
    fun onResumed() {
        val s = _update.value
        if (s is UpdateState.NeedsPermission && installer.canInstall()) startUpdate(s.info)
    }

    fun dismissUpdate() {
        updateJob?.cancel()
        updateJob = null
        _update.value = UpdateState.Idle
    }
}
