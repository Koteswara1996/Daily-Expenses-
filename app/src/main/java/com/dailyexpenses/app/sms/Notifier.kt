package com.dailyexpenses.app.sms

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.dailyexpenses.app.R
import com.dailyexpenses.app.data.Txn
import com.dailyexpenses.app.ui.MainActivity
import com.dailyexpenses.app.ui.formatDate
import com.dailyexpenses.app.ui.formatMoney
import com.dailyexpenses.app.update.UpdateInfo
import java.time.LocalDate

object Notifier {
    private const val CHANNEL_ID = "transactions"
    private const val UPDATES_CHANNEL_ID = "updates"
    private const val UPDATE_NOTIFICATION_ID = Int.MAX_VALUE

    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, "Transactions & bills", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "A summary when a bank or bill SMS is recorded"
        }
        val updates = NotificationChannel(UPDATES_CHANNEL_ID, "App updates", NotificationManager.IMPORTANCE_LOW).apply {
            description = "When a new version of Daily Expenses is available"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(channel, updates))
    }

    private fun canNotify(context: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun notifyUpdate(context: Context, info: UpdateInfo) {
        if (!canNotify(context)) return
        val open = PendingIntent.getActivity(
            context, 1,
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_SHOW_UPDATE, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, UPDATES_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle("Update available: version ${info.versionName}")
            .setContentText("Tap to install the latest Daily Expenses")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(UPDATE_NOTIFICATION_ID, n) }
    }

    fun notifyTxn(context: Context, txn: Txn) {
        if (!canNotify(context)) return

        val amount = txn.amount?.let(::formatMoney)
        val where = txn.merchant?.let { " · $it" }.orEmpty()
        val (title, text) = when (txn.type) {
            TxnType.DEBIT -> "Spent $amount" to "${txn.category}$where"
            TxnType.CREDIT -> "Received $amount" to "${txn.category}$where"
            TxnType.BILL_PAYMENT -> "Bill paid $amount" to "${txn.category}$where"
            TxnType.BILL_DUE -> "Bill due $amount" to
                (txn.dueEpochDay?.let { "Due ${formatDate(LocalDate.ofEpochDay(it))}" } ?: txn.category)
            TxnType.BALANCE -> "Balance ${txn.balance?.let(::formatMoney)}" to "${txn.bank} ${txn.account?.let { "••$it" }.orEmpty()}"
        }
        val balanceLine = if (txn.type != TxnType.BALANCE) txn.balance?.let { "\nBalance: ${formatMoney(it)}" }.orEmpty() else ""

        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text + balanceLine))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(txn.id.toInt(), n) }
    }
}
