package com.dailyexpenses.app

import android.app.Application
import com.dailyexpenses.app.data.AppDatabase
import com.dailyexpenses.app.data.Repository
import com.dailyexpenses.app.sms.Notifier

class DailyExpensesApp : Application() {
    val repository: Repository by lazy { Repository(this, AppDatabase.create(this)) }

    override fun onCreate() {
        super.onCreate()
        Notifier.createChannel(this)
    }
}
