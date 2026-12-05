package casa.mignon.beacon.ui

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import casa.mignon.beacon.AutomationActivity
import casa.mignon.beacon.MainActivity
import casa.mignon.beacon.R

/** Beacon's notifications: what a notification step shows, "Run this automation?", chores due. */
object Notifier {
    const val STEPS = "steps"
    const val CONFIRM = "confirm"
    const val CHORES = "chores"

    fun channels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(STEPS, "From automations", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CONFIRM, "Run this automation?", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CHORES, "Chores due", NotificationManager.IMPORTANCE_DEFAULT))
    }

    fun allowed(c: Context): Boolean = c.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    fun smallIcon(c: Context, key: String): Icon =
        Glyph.icon(c, key) ?: Icon.createWithResource(c, R.drawable.ic_launcher_monochrome)

    /** Opens Beacon (at a page of the web side: "/chores"). */
    fun openApp(c: Context, path: String = "/", code: Int = 0): PendingIntent = PendingIntent.getActivity(
        c, code, Intent(c, MainActivity::class.java).putExtra(MainActivity.EXTRA_PATH, path)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Runs an automation (its id and secret, like a tag would carry them). */
    fun runAutomation(c: Context, payload: String, source: String, code: Int): PendingIntent = PendingIntent.getActivity(
        c, code, Intent(c, AutomationActivity::class.java)
            .putExtra(AutomationActivity.EXTRA_RUN, payload).putExtra(AutomationActivity.EXTRA_SOURCE, source)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun builder(c: Context, channel: String) =
        if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, channel) else @Suppress("DEPRECATION") Notification.Builder(c)

    /** A notification step: `buttons` are (label, payload of the automation it runs). */
    fun step(c: Context, id: Int, title: String, text: String, icon: String, buttons: List<Pair<String, String>>) {
        channels(c)
        val b = builder(c, STEPS)
            .setSmallIcon(smallIcon(c, icon))
            .setContentTitle(title.ifEmpty { "Beacon" })
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(openApp(c, "/automations", id))
            .setAutoCancel(true)
        buttons.take(3).forEachIndexed { n, (label, payload) ->
            b.addAction(Notification.Action.Builder(null as Icon?, label, runAutomation(c, payload, "button", id * 4 + n + 1)).build())
        }
        c.getSystemService(NotificationManager::class.java).notify("step", id, b.build())
    }

    /** A tag's run where a step failed: one quiet line, tapping opens Beacon where the run log says which. */
    fun failed(c: Context, automationId: String, name: String, icon: String) {
        channels(c)
        val id = automationId.hashCode() and 0x3fffffff
        val n = builder(c, STEPS)
            .setSmallIcon(smallIcon(c, icon))
            .setContentTitle(name)
            .setContentText("A step failed. Tap to see which.")
            .setContentIntent(openApp(c, "/automations?log=$automationId", id))
            .setAutoCancel(true)
            .build()
        c.getSystemService(NotificationManager::class.java).notify("failed", id, n)
    }

    /** "Run <name>?" with Run and Cancel, for an automation that asks first. */
    fun confirm(c: Context, id: Int, name: String, icon: String, payload: String) {
        channels(c)
        val cancel = PendingIntent.getActivity(
            c, id * 4 + 3, Intent(c, AutomationActivity::class.java).putExtra(AutomationActivity.EXTRA_DISMISS, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = builder(c, CONFIRM)
            .setSmallIcon(smallIcon(c, icon))
            .setContentTitle(name)
            .setContentText("Run this automation?")
            .setAutoCancel(true)
            .setTimeoutAfter(5 * 60_000L)
            .addAction(Notification.Action.Builder(null as Icon?, "Run", runAutomation(c, payload, "confirm", id * 4 + 1)).build())
            .addAction(Notification.Action.Builder(null as Icon?, "Cancel", cancel).build())
            .build()
        c.getSystemService(NotificationManager::class.java).notify("confirm", id, n)
    }

    /** Something a step would open, Beacon not in front (after a long wait): a notification to tap. */
    fun tapToOpen(c: Context, what: String, intent: Intent) {
        channels(c)
        val id = (what + intent.toUri(0)).hashCode() and 0x3fffffff
        val pi = PendingIntent.getActivity(c, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = builder(c, STEPS)
            .setSmallIcon(smallIcon(c, "bolt"))
            .setContentTitle(what)
            .setContentText("Tap to open.")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        c.getSystemService(NotificationManager::class.java).notify("open", id, n)
    }

    /** An alarm rang an hour with nobody there: it went quiet, one line says so. */
    fun alarmTimedOut(c: Context, name: String) {
        channels(c)
        val n = builder(c, STEPS)
            .setSmallIcon(smallIcon(c, "alarm"))
            .setContentTitle(name.ifEmpty { "Alarm" })
            .setContentText("Stopped after ringing for an hour.")
            .setContentIntent(openApp(c, "/alarms", 7101))
            .setAutoCancel(true)
            .build()
        c.getSystemService(NotificationManager::class.java).notify("alarm", 7101, n)
    }

    fun cancelConfirm(c: Context, id: Int) = c.getSystemService(NotificationManager::class.java).cancel("confirm", id)
}
