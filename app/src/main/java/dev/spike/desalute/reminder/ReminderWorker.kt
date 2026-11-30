package dev.spike.desalute.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.spike.desalute.DeSaluteApp

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as DeSaluteApp).container
        val settings = container.settings.current()
        if (settings.reminderEnabled) {
            ReminderNotifications.show(applicationContext, weekly = ReminderPlan.isWeekly(settings))
        }
        container.reminderScheduler.scheduleFollowing()
        return Result.success()
    }
}
