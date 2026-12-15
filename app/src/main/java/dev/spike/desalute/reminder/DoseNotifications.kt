package dev.spike.desalute.reminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dev.spike.desalute.MainActivity
import dev.spike.desalute.R

/**
 * Dose notifications. They only lead back to the app: recording a dose needs the diary unlocked.
 * Names appear only when the user turned them on; the lock-screen version never has them.
 */
object DoseNotifications {
    private const val CHANNEL_ID = "dose_reminder"
    private const val DUE_ID = 2
    private const val MISSED_ID = 3
    private const val LOW_ID = 4

    /** Tap on a dose notification: unlock, then the medications screen. */
    const val ACTION_OPEN_MEDICATIONS = "dev.spike.desalute.action.OPEN_MEDICATIONS"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.dose_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.dose_channel_description)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun dismiss(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancel(DUE_ID)
        manager.cancel(MISSED_ID)
        manager.cancel(LOW_ID)
    }

    /** One notification for every medication due at the same time; [names] empty = hidden. */
    fun showDue(context: Context, count: Int, names: List<String>) {
        val generic = context.resources.getQuantityString(R.plurals.dose_notify_due, count, count)
        val text = if (names.isEmpty()) generic else context.getString(R.string.dose_notify_due_names, names.joinToString(", "))
        notify(context, DUE_ID, text, generic)
    }

    /** Medications expected to have reached their "running low" threshold; [names] empty = hidden. */
    fun showLow(context: Context, count: Int, names: List<String>) {
        val generic = context.resources.getQuantityString(R.plurals.dose_notify_low, count, count)
        val text = if (names.isEmpty()) generic else context.getString(R.string.dose_notify_low_names, names.joinToString(", "))
        notify(context, LOW_ID, text, generic)
    }

    fun showMissed(context: Context) {
        val text = context.getString(R.string.dose_notify_missed)
        notify(context, MISSED_ID, text, text)
    }

    private fun notify(context: Context, id: Int, text: String, publicText: String) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        val open = PendingIntent.getActivity(
            context,
            REQUEST_OPEN,
            Intent(context, MainActivity::class.java)
                .setAction(ACTION_OPEN_MEDICATIONS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        fun base(body: String) = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setCategory(Notification.CATEGORY_REMINDER)
        val notification = base(text)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(base(publicText).build())
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(id, notification)
    }

    private const val REQUEST_OPEN = 10
}
