package com.dailyexpenses.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.YearMonth

class MainActivity : ComponentActivity() {
    /** Set when the user taps the "update available" notification. */
    private val showUpdateRequest = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        setContent {
            DailyExpensesTheme {
                AppRoot(
                    showUpdateRequested = showUpdateRequest.value,
                    onUpdateRequestHandled = { showUpdateRequest.value = false },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_SHOW_UPDATE, false) == true) {
            showUpdateRequest.value = true
            intent.removeExtra(EXTRA_SHOW_UPDATE)
        }
    }

    companion object {
        const val EXTRA_SHOW_UPDATE = "show_update"
    }
}

private fun hasSmsPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

private val requestedPermissions: Array<String> = buildList {
    add(Manifest.permission.READ_SMS)
    add(Manifest.permission.RECEIVE_SMS)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

@Composable
private fun AppRoot(
    showUpdateRequested: Boolean,
    onUpdateRequestHandled: () -> Unit,
    vm: AppViewModel = viewModel(),
) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(hasSmsPermission(context)) }
    var askedOnce by rememberSaveable { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        askedOnce = true
        granted = hasSmsPermission(context)
        if (granted) vm.sync(full = true, announce = true)
    }

    // Catch up on any SMS that arrived while the app was closed.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        granted = hasSmsPermission(context)
        if (granted) vm.sync(full = false)
        vm.onResumed()
    }

    LaunchedEffect(showUpdateRequested) {
        if (showUpdateRequested) {
            vm.checkForUpdates(userInitiated = true)
            onUpdateRequestHandled()
        }
    }

    val update by vm.update.collectAsState()
    UpdateDialog(
        state = update,
        currentVersion = vm.versionName,
        onUpdate = vm::startUpdate,
        onOpenPermission = { context.startActivity(vm.permissionIntent()) },
        onDismiss = vm::dismissUpdate,
    )

    if (!granted) {
        PermissionScreen(
            showSettings = askedOnce,
            onGrant = { launcher.launch(requestedPermissions) },
            onOpenSettings = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            },
        )
    } else {
        MainScaffold(vm)
    }
}

private enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Outlined.Home),
    TRANSACTIONS("Transactions", Icons.AutoMirrored.Outlined.ReceiptLong),
    BILLS("Bills", Icons.Outlined.Receipt),
    ACCOUNTS("Accounts", Icons.Outlined.AccountBalance),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScaffold(vm: AppViewModel) {
    val txns by vm.transactions.collectAsState()
    val syncing by vm.syncing.collectAsState()
    val message by vm.message.collectAsState()

    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var month by rememberSaveable { mutableStateOf(YearMonth.now()) }
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            vm.messageShown()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (tab == Tab.HOME) "Daily Expenses" else tab.label) },
                actions = {
                    if (syncing) {
                        CircularProgressIndicator(Modifier.size(22.dp).padding(end = 2.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(14.dp))
                    } else {
                        IconButton(onClick = { vm.sync(full = false, announce = true) }) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Check for new SMS")
                        }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "More") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Scan all messages again") },
                                onClick = { menuOpen = false; vm.sync(full = true, announce = true) },
                            )
                            DropdownMenuItem(
                                text = { Text("Reset & re-import") },
                                onClick = { menuOpen = false; confirmReset = true },
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Check for updates") },
                                onClick = { menuOpen = false; vm.checkForUpdates(userInitiated = true) },
                            )
                            DropdownMenuItem(
                                text = { Text("Version ${vm.versionName}") },
                                onClick = {},
                                enabled = false,
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { Icon(t.icon, contentDescription = null) },
                        label = { Text(t.label) },
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val list = txns
        val inner = PaddingValues(bottom = 24.dp)
        Box(Modifier.padding(padding).fillMaxSize()) {
            when {
                list == null || (list.isEmpty() && syncing) -> Column(
                    Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Reading your messages…")
                }
                else -> when (tab) {
                    Tab.HOME -> HomeScreen(
                        all = list,
                        month = month,
                        onMonthChange = { month = it },
                        onOpen = { selectedId = it.id },
                        onSeeBills = { tab = Tab.BILLS },
                        onSeeAccounts = { tab = Tab.ACCOUNTS },
                        contentPadding = inner,
                    )
                    Tab.TRANSACTIONS -> TransactionsScreen(list, onOpen = { selectedId = it.id }, contentPadding = inner)
                    Tab.BILLS -> BillsScreen(
                        list,
                        onOpen = { selectedId = it.id },
                        onMarkPaid = { vm.setMarkedPaid(it, true) },
                        contentPadding = inner,
                    )
                    Tab.ACCOUNTS -> AccountsScreen(list, onOpen = { selectedId = it.id }, contentPadding = inner)
                }
            }
        }

        val selected = list?.firstOrNull { it.id == selectedId }
        if (selected != null) {
            DetailSheet(
                txn = selected,
                paid = selected.isPaid(list),
                onDismiss = { selectedId = null },
                onCategory = { vm.setCategory(selected, it) },
                onMarkPaid = { vm.setMarkedPaid(selected, it) },
                onRemove = { selectedId = null; vm.remove(selected) },
            )
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset & re-import?") },
            text = { Text("This clears category changes and removed entries, then reads every SMS again.") },
            confirmButton = { TextButton(onClick = { confirmReset = false; vm.resetAndReimport() }) { Text("Reset") } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PermissionScreen(showSettings: Boolean, onGrant: () -> Unit, onOpenSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Outlined.Sms, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(16.dp))
        Text("Track money automatically", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        Text(
            "Daily Expenses reads bank and bill SMS to record your spending, income, bill payments, " +
                "bill reminders and account balances. No typing needed.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                "Private by design: messages are processed and stored only on this phone and are never " +
                    "uploaded. The internet is used only to check for app updates. Personal chats are ignored.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(28.dp))
        Button(onClick = onGrant, modifier = Modifier.fillMaxWidth()) { Text("Allow SMS access") }
        if (showSettings) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) { Text("Open app settings") }
            Spacer(Modifier.height(8.dp))
            Text(
                "If the permission dialog no longer appears, enable SMS under Permissions in app settings.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
