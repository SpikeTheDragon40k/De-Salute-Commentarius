package dev.spike.desalute.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.spike.desalute.DeSaluteApp
import kotlinx.coroutines.launch

/**
 * Re-plans the reminders after a reboot, an app update or a change of clock or time zone. Only a
 * reboot looks for dose reminders that fell while the phone was off: moving the clock is not that.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> {
                val pending = goAsync()
                val container = (context.applicationContext as DeSaluteApp).container
                container.appScope.launch {
                    try {
                        container.reminderScheduler.sync()
                        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
                            container.doseAlarms.catchUp()
                        } else {
                            container.doseAlarms.schedule()
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}
