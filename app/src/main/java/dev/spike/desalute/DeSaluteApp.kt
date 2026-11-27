package dev.spike.desalute

import android.app.Application
import dev.spike.desalute.reminder.ReminderNotifications
import kotlinx.coroutines.launch

class DeSaluteApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ReminderNotifications.createChannel(this)
        container.appScope.launch { container.reminderScheduler.sync() }
    }
}
