package dev.spike.desalute.reminder

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import dev.spike.desalute.data.AppSettings
import dev.spike.desalute.data.SettingsRepository
import java.time.Clock
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * One-time work for the next reminder; each run schedules the following one. This avoids the
 * drift of a 7-day periodic request and follows time-zone and daylight-saving changes.
 */
class ReminderScheduler(
    private val context: Context,
    private val settings: SettingsRepository,
    private val clock: () -> Clock,
) {
    /** Re-plans from scratch: after a settings change, at app start, after reboot or a zone change. */
    suspend fun sync() = schedule(settings.current(), ExistingWorkPolicy.REPLACE)

    /** Called by the worker that just fired: queues the next run after itself. */
    suspend fun scheduleFollowing() = schedule(settings.current(), ExistingWorkPolicy.APPEND_OR_REPLACE)

    private fun schedule(s: AppSettings, policy: ExistingWorkPolicy) {
        val workManager = WorkManager.getInstance(context)
        if (!s.reminderEnabled) {
            workManager.cancelUniqueWork(WORK_NAME)
            return
        }
        // A minute of margin so a run that starts a little early can't schedule itself again.
        val now = ZonedDateTime.now(clock()).plusMinutes(1)
        val next = ReminderSchedule.nextFire(now, s.reminderDay, s.reminderTime)
        val delay = Duration.between(ZonedDateTime.now(clock()), next).toMillis().coerceAtLeast(0)
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .build()
        workManager.enqueueUniqueWork(WORK_NAME, policy, request)
    }

    private companion object {
        const val WORK_NAME = "weekly_reminder"
    }
}
