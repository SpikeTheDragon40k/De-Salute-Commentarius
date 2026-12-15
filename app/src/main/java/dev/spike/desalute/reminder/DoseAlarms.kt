package dev.spike.desalute.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.spike.desalute.DeSaluteApp
import dev.spike.desalute.data.MedicationWithTimes
import dev.spike.desalute.data.SettingsRepository
import java.time.Clock
import java.time.Instant
import java.time.ZonedDateTime
import kotlinx.coroutines.launch

/**
 * Exact alarms for dose times. Only the next alarm is set; each one plans the following. Without
 * the "Alarms & reminders" permission the alarm may come up to [INEXACT_WINDOW_MS] late.
 */
class DoseAlarms(
    private val context: Context,
    private val settings: SettingsRepository,
    private val store: DosePlanStore,
    private val clock: () -> Clock,
) {
    private val alarmManager get() = context.getSystemService(AlarmManager::class.java)

    fun canBeExact(): Boolean = alarmManager.canScheduleExactAlarms()

    /** Copies the schedule out of the unlocked database; nothing is kept with reminders off. */
    suspend fun replacePlan(meds: List<MedicationWithTimes>, enabled: Boolean, showNames: Boolean) {
        val clock = clock()
        val now = clock.millis()
        // The app is open: what is due so far is on screen, so it counts as handled.
        store.update { old ->
            DosePlan.from(
                if (enabled) meds else emptyList(),
                showNames,
                handledUpTo = now,
                today = java.time.LocalDate.now(clock),
                zone = clock.zone,
            ).keepNotified(old, now)
        }
        schedule()
    }

    /** No diary any more (first run or started over): no plan, no alarm. */
    suspend fun clear() {
        store.clear()
        alarmManager.cancel(pendingIntent(null))
    }

    /** Sets the alarm for the next dose time, or cancels it. */
    suspend fun schedule() {
        val plan = store.read()
        val next = if (settings.current().doseReminders) plan.nextFire(ZonedDateTime.now(clock())) else null
        if (next == null) {
            alarmManager.cancel(pendingIntent(null))
            return
        }
        val at = next.toInstant().toEpochMilli()
        val pending = pendingIntent(at)
        if (canBeExact()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        } else {
            alarmManager.setWindow(AlarmManager.RTC_WAKEUP, at, INEXACT_WINDOW_MS, pending)
        }
    }

    /** The alarm for [at] fired: notify, mention reminders that could not be shown, plan the next. */
    suspend fun onAlarm(at: Long) {
        val now = ZonedDateTime.now(clock())
        val plan = store.read()
        if (settings.current().doseReminders) {
            val handled = plan.handledUpTo
            val due = if (handled == null || at > handled) {
                plan.dueAt(Instant.ofEpochMilli(at).atZone(now.zone))
            } else {
                emptyList()
            }
            val missed = plan.missed(now) - due.size
            if (due.isNotEmpty()) {
                DoseNotifications.showDue(
                    context,
                    count = due.distinctBy { it.medicationId }.size,
                    names = due.mapNotNull { it.name }.distinct(),
                )
            }
            if (missed > 0) DoseNotifications.showMissed(context)
            val low = plan.lowDue(now.toInstant().toEpochMilli())
            if (low.isNotEmpty()) {
                DoseNotifications.showLow(context, count = low.size, names = low.mapNotNull { it.name })
            }
        }
        val shown = plan.lowDue(now.toInstant().toEpochMilli()).map { it.medicationId }.toSet()
        store.update { p ->
            p.copy(
                handledUpTo = now.toInstant().toEpochMilli(),
                lowStock = p.lowStock.map { if (it.medicationId in shown) it.copy(notified = true) else it },
            )
        }
        schedule()
    }

    /** After a reboot: say once if reminders fell while the phone was off, then plan again. */
    suspend fun catchUp() {
        val now = ZonedDateTime.now(clock())
        if (settings.current().doseReminders && store.read().missed(now) > 0) DoseNotifications.showMissed(context)
        store.update { it.copy(handledUpTo = now.toInstant().toEpochMilli()) }
        schedule()
    }

    private fun pendingIntent(at: Long?): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, DoseAlarmReceiver::class.java)
            .setAction(ACTION_DOSE_ALARM)
            .apply { if (at != null) putExtra(EXTRA_AT, at) },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val ACTION_DOSE_ALARM = "dev.spike.desalute.action.DOSE_ALARM"
        const val EXTRA_AT = "at"
        const val INEXACT_WINDOW_MS = 10 * 60_000L
    }
}

/** Receives our own dose alarms, and the system's note that exact alarms were allowed or not. */
class DoseAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as DeSaluteApp).container
        val action = intent.action
        if (action != DoseAlarms.ACTION_DOSE_ALARM &&
            action != AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        ) {
            return
        }
        val pending = goAsync()
        container.appScope.launch {
            try {
                val at = intent.getLongExtra(DoseAlarms.EXTRA_AT, -1L)
                if (action == DoseAlarms.ACTION_DOSE_ALARM && at > 0) {
                    container.doseAlarms.onAlarm(at)
                } else {
                    container.doseAlarms.schedule()
                }
            } finally {
                pending.finish()
            }
        }
    }
}
