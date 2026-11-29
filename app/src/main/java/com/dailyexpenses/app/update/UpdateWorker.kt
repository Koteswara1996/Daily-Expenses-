package com.dailyexpenses.app.update

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dailyexpenses.app.sms.Notifier
import java.util.concurrent.TimeUnit

/** Checks GitHub for a new version once a day and posts a notification when one is out. */
class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val info = runCatching { UpdateChecker.checkForUpdate() }.getOrElse { return Result.retry() }
            ?: return Result.success()
        val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // Notify once per version.
        if (prefs.getInt(KEY_NOTIFIED, 0) != info.versionCode) {
            Notifier.notifyUpdate(applicationContext, info)
            prefs.edit().putInt(KEY_NOTIFIED, info.versionCode).apply()
        }
        return Result.success()
    }

    companion object {
        private const val PREFS = "updates"
        private const val KEY_NOTIFIED = "notified_version"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<UpdateWorker>(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork("update-check", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
