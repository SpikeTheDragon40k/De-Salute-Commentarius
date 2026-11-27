package dev.spike.desalute

import android.app.Application
import dev.spike.desalute.export.ShareHelper
import dev.spike.desalute.reminder.ReminderNotifications
import kotlinx.coroutines.launch

class DeSaluteApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ReminderNotifications.createChannel(this)
        // Leftover exports from an earlier run are deleted.
        container.appScope.launch { ShareHelper.clear(this@DeSaluteApp) }
        container.appScope.launch { container.reminderScheduler.sync() }
    }
}
