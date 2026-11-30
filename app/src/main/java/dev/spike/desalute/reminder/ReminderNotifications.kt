package dev.spike.desalute.reminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import dev.spike.desalute.MainActivity
import dev.spike.desalute.R
import dev.spike.desalute.ui.theme.RomanDays
import java.time.LocalDate

/** The reminder notification. Its text is always generic: never a value, never a name. */
object ReminderNotifications {
    private const val CHANNEL_ID = "weekly_reminder"
    private const val NOTIFICATION_ID = 1
    /** Notification button: unlock, then straight to the entry form. */
    const val ACTION_ADD_ENTRY = "dev.spike.desalute.action.ADD_ENTRY"

    /** Tap on the notification itself: unlock, then the diary. */
    const val ACTION_OPEN_DIARY = "dev.spike.desalute.action.OPEN_DIARY"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.reminder_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.reminder_channel_description)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** Removes the reminder once the user acted on it (a button tap doesn't do that by itself). */
    fun dismiss(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }

    fun canNotify(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    /** Weekly reminders keep the "weekly entry" text; more frequent ones say "a measurement". */
    fun show(context: Context, weekly: Boolean) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        // Two explicit intents to our own activity, told apart by action and request code.
        fun intentFor(action: String, requestCode: Int) = PendingIntent.getActivity(
            context,
            requestCode,
            Intent(context, MainActivity::class.java)
                .setAction(action)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val openDiary = intentFor(ACTION_OPEN_DIARY, 0)
        val addEntry = Notification.Action.Builder(
            Icon.createWithResource(context, R.drawable.ic_add),
            context.getString(R.string.reminder_action_add),
            intentFor(ACTION_ADD_ENTRY, 1),
        ).build()
        fun base() = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(
                context.getString(
                    when {
                        RomanDays.isIdesOfMarch(LocalDate.now()) ->
                            if (weekly) R.string.reminder_text_ides else R.string.reminder_text_ides_measurement
                        weekly -> R.string.reminder_text
                        else -> R.string.reminder_text_measurement
                    },
                ),
            )
            .setCategory(Notification.CATEGORY_REMINDER)
        val notification = base()
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(base().build())
            .setContentIntent(openDiary)
            .addAction(addEntry)
            .setAutoCancel(true)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }
}
