package com.spzgroup.spz

import android.app.Application
import com.spzgroup.spz.data.AppDatabase
import com.spzgroup.spz.data.AppRepository
import com.spzgroup.spz.data.AppSettings
import com.spzgroup.spz.discover.DiscoverRepository
import com.spzgroup.spz.discover.DownloadCenter
import com.spzgroup.spz.reminders.ReminderNotifications
import com.spzgroup.spz.timer.FocusTimer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SpzApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // One database for the whole app
    private val database: AppDatabase by lazy { AppDatabase.create(this) }

    val downloads: DownloadCenter by lazy { DownloadCenter(this) }

    val repository: AppRepository by lazy { AppRepository(database, this, downloads) }

    // Free books and audiobooks (Discover tab)
    val discover: DiscoverRepository by lazy { DiscoverRepository(database, downloads, appScope) }

    val settings: AppSettings by lazy { AppSettings(this) }

    // "by lazy" because SharedPreferences can only be opened once the app has started
    val focusTimer: FocusTimer by lazy {
        FocusTimer(getSharedPreferences("focus_timer", MODE_PRIVATE))
    }

    override fun onCreate() {
        super.onCreate()
        ReminderNotifications.createChannel(this)

        appScope.launch { repository.rescheduleReminders() }
    }
}
