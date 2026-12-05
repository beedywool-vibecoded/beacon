package casa.mignon.beacon.chores

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import casa.mignon.beacon.Store
import casa.mignon.beacon.alarms.Alarms
import casa.mignon.beacon.ui.Notifier
import java.text.DateFormat
import java.util.Date

/**
 * Chores on the phone: when one is due, a notification that stays until the chore is done (its tag,
 * or Done in the app: the notification itself has no Done button, on purpose). Battery: exactly one
 * alarm, for the next chore to fall due, in an inexact 10-minute window (Android groups it with other
 * wake-ups; a chore a few minutes late doesn't matter). A boot receiver re-arms it after a restart,
 * enabled only while at least one chore exists.
 */
object Chores {
    private const val TAG = "chore"
    const val WINDOW_MS = 10 * 60_000L

    fun markDone(c: Context, id: String, at: Long = System.currentTimeMillis()): Boolean {
        val chores = Schedule.parse(Store.get(c, Schedule.KEY))
        if (chores.none { it.id == id }) return false
        synchronized(this) {
            val done = Schedule.parseDone(Store.get(c, Schedule.DONE_KEY))
            done.getOrPut(id) { mutableListOf() }.add(at)
            Store.put(c, Schedule.DONE_KEY, Schedule.doneToJson(done))
        }
        sync(c)
        return true
    }

    fun find(c: Context, id: String): Chore? = Schedule.parse(Store.get(c, Schedule.KEY)).firstOrNull { it.id == id }

    /** Notifications for the chores due now, the one alarm for the next, the boot receiver on or off. */
    fun sync(c: Context, now: Long = System.currentTimeMillis()) {
        val chores = Schedule.parse(Store.get(c, Schedule.KEY))
        val done = Schedule.parseDone(Store.get(c, Schedule.DONE_KEY))
        val (due, next) = Schedule.plan(chores, done, now)
        val nm = c.getSystemService(NotificationManager::class.java)
        val dueIds = due.map { notifId(it.id) }.toSet()
        nm.activeNotifications.filter { it.tag == TAG && it.id !in dueIds }.forEach { nm.cancel(TAG, it.id) }
        if (Notifier.allowed(c)) due.forEach { post(c, it, Schedule.dueAt(it, done[it.id]?.lastOrNull())) }

        val am = c.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            c, 1, Intent(c, ChoreReceiver::class.java).setAction(ChoreReceiver.ALARM),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (next != null) am.setWindow(AlarmManager.RTC_WAKEUP, next, WINDOW_MS, pi) else am.cancel(pi)

        BootReceiver.update(c)
    }

    private fun notifId(id: String) = id.hashCode() and 0x7fffffff

    private fun post(c: Context, ch: Chore, dueAt: Long) {
        Notifier.channels(c)
        val id = notifId(ch.id)
        // Swiped away anyway (Android 14+ lets people dismiss ongoing notifications): it comes back
        val again = PendingIntent.getBroadcast(
            c, id, Intent(c, ChoreReceiver::class.java).setAction(ChoreReceiver.REPOST),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val since = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(dueAt))
        val day = if (System.currentTimeMillis() - dueAt > 20 * 3600_000L) DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(dueAt)) + " " else ""
        val n = (if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, Notifier.CHORES) else @Suppress("DEPRECATION") Notification.Builder(c))
            .setSmallIcon(Notifier.smallIcon(c, ch.icon.ifEmpty { "chores" }))
            .setContentTitle(ch.name.ifEmpty { "Chore" })
            .setContentText("Due since $day$since. Tap its tag when it's done.")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setWhen(dueAt)
            .setShowWhen(true)
            .setContentIntent(Notifier.openApp(c, "/chores", id))
            .setDeleteIntent(again)
            .build()
        n.flags = n.flags or Notification.FLAG_NO_CLEAR
        c.getSystemService(NotificationManager::class.java).notify(TAG, id, n)
    }
}

/** The one chore alarm went off, or a chore notification was swiped away: everything is worked out again. */
class ChoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Chores.sync(context)
    }

    companion object {
        const val ALARM = "casa.mignon.beacon.CHORE_ALARM"
        const val REPOST = "casa.mignon.beacon.CHORE_REPOST"
    }
}

/**
 * After a restart (alarms don't survive one), a clock or time zone change, an update, or "Alarms on
 * time" allowed: re-arms the chore alarm and the alarm clock. Disabled in the manifest; Chores.sync
 * and Alarms.sync enable it only while chores or alarms exist.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Chores.sync(context)
        Alarms.sync(context)
    }

    companion object {
        fun update(c: Context) {
            val needed = Schedule.parse(Store.get(c, Schedule.KEY)).isNotEmpty() || Alarms.list(c).isNotEmpty()
            val state = if (needed) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            c.packageManager.setComponentEnabledSetting(ComponentName(c, BootReceiver::class.java), state, PackageManager.DONT_KILL_APP)
        }
    }
}
