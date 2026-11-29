package com.dailyexpenses.app.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.dailyexpenses.app.DailyExpensesApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Picks up bank / bill SMS the moment they arrive, even when the app is closed. */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (messages.isEmpty()) return

        // Long messages arrive in parts; join them per sender.
        val bySender = messages.groupBy { it.originatingAddress.orEmpty() }
        val repo = (context.applicationContext as DailyExpensesApp).repository
        val pending = goAsync()
        scope.launch {
            try {
                for ((sender, parts) in bySender) {
                    if (sender.isEmpty()) continue
                    val body = parts.joinToString("") { it.messageBody.orEmpty() }
                    val saved = repo.saveIncoming(sender, body, System.currentTimeMillis())
                    if (saved != null) Notifier.notifyTxn(context, saved)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
