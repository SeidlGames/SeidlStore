package eu.seidl.store.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import eu.seidl.store.MainActivity
import eu.seidl.store.R
import eu.seidl.store.install.InstallEvents

/** The store's notifications: updates found (when they are not installed by themselves), and an install that waits for a tap. */
class UpdateNotifier(private val context: Context) : InstallEvents.UserActionHandler {

    fun allowed(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun ensureChannel() {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) != null) return
        val channel = NotificationChannel(CHANNEL, context.getString(R.string.notify_channel), NotificationManager.IMPORTANCE_LOW)
        channel.description = context.getString(R.string.notify_channel_text)
        manager.createNotificationChannel(channel)
    }

    /** "N updates available", tap opens the store. */
    fun updatesAvailable(names: List<String>) {
        if (!allowed() || names.isEmpty()) return
        ensureChannel()
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val title = context.resources.getQuantityString(R.plurals.notify_updates_title, names.size, names.size)
        notify(ID_UPDATES, title, names.joinToString(", "), open)
    }

    /**
     * Updates wait because the phone blocks the store's installs (Samsung's Automatische Sperre,
     * a policy); tap opens the store, which says what to change. Replaces "N updates available".
     */
    fun updatesBlocked(names: List<String>, samsung: Boolean) {
        if (!allowed() || names.isEmpty()) return
        ensureChannel()
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = context.getString(if (samsung) R.string.notify_blocked_text_samsung else R.string.notify_blocked_text, names.joinToString(", "))
        notify(ID_UPDATES, context.getString(R.string.notify_blocked_title), text, open)
    }

    /** An install the system wants confirmed while the store was in the background. */
    override fun onUserActionNeeded(context: Context, packageName: String?, name: String?, confirm: Intent) {
        if (!allowed()) return
        ensureChannel()
        val pending = PendingIntent.getActivity(
            context, packageName.hashCode(), confirm, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // A first install has no installed label yet: the catalogue's name, then the package name.
        val label = name ?: packageName?.let { appName(it) } ?: context.getString(R.string.app_name)
        notify(ID_CONFIRM_BASE + packageName.hashCode(), context.getString(R.string.notify_finish_title, label), context.getString(R.string.notify_finish_text), pending)
    }

    /** The install is over: its "tap to confirm" leads nowhere now. */
    fun clearConfirm(packageName: String) =
        NotificationManagerCompat.from(context).cancel(ID_CONFIRM_BASE + packageName.hashCode())

    fun clearUpdates() = NotificationManagerCompat.from(context).cancel(ID_UPDATES)

    private fun appName(packageName: String): String = runCatching {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))).toString()
    }.getOrDefault(packageName)

    private fun notify(id: Int, title: String, text: String, tap: PendingIntent) {
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // The permission was taken away between the check and the post.
        }
    }

    private companion object {
        const val CHANNEL = "updates"
        const val ID_UPDATES = 1
        const val ID_CONFIRM_BASE = 1000
    }
}
