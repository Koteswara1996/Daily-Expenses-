package com.dailyexpenses.app.data

import android.content.Context
import android.provider.Telephony
import com.dailyexpenses.app.sms.SmsParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class Repository(private val context: Context, db: AppDatabase) {
    private val dao = db.txnDao()
    private val ignoredDao = db.ignoredDao()
    private val prefs = context.getSharedPreferences("sync", Context.MODE_PRIVATE)

    val transactions: Flow<List<Txn>> = dao.observeAll()

    /**
     * Reads the SMS inbox and stores every financial message not already saved.
     * With [full] = false only messages newer than the last scan (minus a safety
     * margin) are read. Returns how many new entries were added.
     */
    suspend fun importInbox(full: Boolean): Int = withContext(Dispatchers.IO) {
        val since = if (full) 0L else (prefs.getLong(KEY_LAST_SCAN, 0L) - 2 * DAY_MS).coerceAtLeast(0L)
        val ignored = ignoredDao.all().toHashSet()
        val found = mutableListOf<Txn>()
        val projection = arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE)
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            projection,
            "${Telephony.Sms.DATE} > ?",
            arrayOf(since.toString()),
            "${Telephony.Sms.DATE} DESC",
        )?.use { c ->
            val iAddr = c.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val iBody = c.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val iDate = c.getColumnIndexOrThrow(Telephony.Sms.DATE)
            while (c.moveToNext()) {
                val sender = c.getString(iAddr) ?: continue
                val body = c.getString(iBody) ?: continue
                val date = c.getLong(iDate)
                val parsed = runCatching { SmsParser.parse(sender, body, date) }.getOrNull() ?: continue
                if (parsed.dedupKey in ignored) continue
                found += Txn.from(parsed, sender, body, date)
            }
        }
        var added = 0
        found.chunked(500).forEach { chunk -> added += dao.insertAll(chunk).count { it > 0 } }
        prefs.edit().putLong(KEY_LAST_SCAN, System.currentTimeMillis()).apply()
        added
    }

    /** Stores a single incoming SMS. Returns the saved entry, or null if not financial / duplicate. */
    suspend fun saveIncoming(sender: String, body: String, timestamp: Long): Txn? = withContext(Dispatchers.IO) {
        val parsed = SmsParser.parse(sender, body, timestamp) ?: return@withContext null
        if (parsed.dedupKey in ignoredDao.all()) return@withContext null
        val txn = Txn.from(parsed, sender, body, timestamp)
        val id = dao.insert(txn)
        if (id > 0) txn.copy(id = id) else null
    }

    suspend fun setCategory(id: Long, category: String) = dao.setCategory(id, category)

    suspend fun setMarkedPaid(id: Long, paid: Boolean) = dao.setMarkedPaid(id, paid)

    /** Removes an entry and remembers it so re-scans skip that SMS. */
    suspend fun remove(txn: Txn) {
        ignoredDao.add(IgnoredSms(txn.dedupKey))
        dao.delete(txn.id)
    }

    /** Wipes everything (including user edits) and scans the whole inbox again. */
    suspend fun resetAndReimport(): Int {
        dao.clear()
        ignoredDao.clear()
        return importInbox(full = true)
    }

    private companion object {
        const val KEY_LAST_SCAN = "last_scan"
        const val DAY_MS = 24L * 60 * 60 * 1000
    }
}
