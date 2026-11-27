package dev.spike.desalute.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.spike.desalute.DeSaluteApp
import kotlinx.coroutines.launch

/** Re-plans the reminder after a reboot or a change of clock or time zone. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            -> {
                val pending = goAsync()
                val container = (context.applicationContext as DeSaluteApp).container
                container.appScope.launch {
                    try {
                        container.reminderScheduler.sync()
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}
