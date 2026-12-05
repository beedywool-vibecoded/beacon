package casa.mignon.beacon.alarms

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import casa.mignon.beacon.MainActivity
import casa.mignon.beacon.Store
import casa.mignon.beacon.chores.BootReceiver
import casa.mignon.beacon.lights.BleLight
import casa.mignon.beacon.lights.Elk
import java.time.ZoneId

/**
 * Alarms on the phone. Battery: exactly one alarm clock (AlarmManager.setAlarmClock: exact, through
 * Doze, the alarm icon in the status bar and the time in Quick Settings and on the lock screen) for
 * the next alarm or the snooze, cancelled when none is on. A sunrise adds one exact wake-up at a time,
 * a step every 30 s (a short Bluetooth write each) in the minutes before. The ringing itself is
 * [AlarmService], a foreground service that lives only while it rings.
 *
 * The web side writes the alarms ("beacon.alarms"); this side alone writes "beacon.alarmState" (when
 * each rang, the snooze, the ringing now) and is the authority while an alarm rings.
 */
object Alarms {
    private const val RING_CODE = 40
    private const val SUNRISE_CODE = 41
    private const val SHOW_CODE = 42

    fun list(c: Context): List<Alarm> = AlarmPlan.parse(Store.get(c, AlarmPlan.KEY))

    fun find(c: Context, id: String): Alarm? = list(c).firstOrNull { it.id == id }

    @Synchronized
    fun state(c: Context): AlarmState = AlarmPlan.parseState(Store.get(c, AlarmPlan.STATE_KEY))

    /** Changes the native state in one go (the service, the receivers and the plugin all write it). */
    @Synchronized
    fun update(c: Context, f: (AlarmState) -> AlarmState): AlarmState {
        val next = f(state(c))
        Store.put(c, AlarmPlan.STATE_KEY, AlarmPlan.stateToJson(next))
        return next
    }

    /** The alarm clock went off: the ringing state is written here (the service or the fallback show it). */
    fun begin(c: Context, next: Next): Ringing? {
        var shown: Ringing? = null
        update(c) { st ->
            val (out, r) = AlarmPlan.begin(st, next, find(c, next.id) != null, System.currentTimeMillis(), AlarmPlan.newCode())
            shown = r
            out
        }
        // The next alarm (not this time again) is armed while this one rings
        sync(c)
        return shown
    }

    fun canExact(c: Context): Boolean = Build.VERSION.SDK_INT < 31 || c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun ringIntent(c: Context) = PendingIntent.getBroadcast(
        c, RING_CODE, Intent(c, AlarmReceiver::class.java).setAction(AlarmReceiver.RING),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun sunriseIntent(c: Context) = PendingIntent.getBroadcast(
        c, SUNRISE_CODE, Intent(c, AlarmReceiver::class.java).setAction(AlarmReceiver.SUNRISE),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Tapping the time in Quick Settings or on the lock screen: Beacon on the Alarms page */
    fun showIntent(c: Context): PendingIntent = PendingIntent.getActivity(
        c, SHOW_CODE, Intent(c, MainActivity::class.java).putExtra(MainActivity.EXTRA_PATH, "/alarms")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /**
     * Arms the one alarm clock for what comes next (or cancels it: no icon), the sunrise's first
     * step, drops a snooze whose alarm is gone or off, and turns the boot receiver on or off.
     */
    fun sync(c: Context, now: Long = System.currentTimeMillis()) {
        val alarms = list(c)
        val st = update(c) { s -> s.copy(snooze = AlarmPlan.keepSnooze(alarms, s.snooze), rang = s.rang.filterKeys { k -> alarms.any { it.id == k } }) }
        val next = AlarmPlan.plan(alarms, st, now, ZoneId.systemDefault())
        val am = c.getSystemService(AlarmManager::class.java)
        val ring = ringIntent(c)
        if (next == null) {
            am.cancel(ring)
        } else {
            Store.put(c, NEXT_KEY, "${next.id}|${next.slot}|${next.snooze}")
            try {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(next.at, showIntent(c)), ring)
            } catch (e: SecurityException) {
                // "Alarms on time" not allowed (Settings → Access says so): as close as Android lets it
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, ring)
            }
        }
        armSunrise(c, alarms, next, now)
        BootReceiver.update(c)
    }

    /** What the armed alarm clock stands for (the alarm's id, its slot, a snooze), read when it fires. */
    private const val NEXT_KEY = "beacon.alarmNext"

    fun armed(c: Context): Next? {
        val p = Store.get(c, NEXT_KEY)?.split('|') ?: return null
        if (p.size != 3) return null
        val slot = p[1].toLongOrNull() ?: return null
        return Next(p[0], slot, slot, p[2] == "true")
    }

    private fun armSunrise(c: Context, alarms: List<Alarm>, next: Next?, now: Long) {
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = sunriseIntent(c)
        val a = next?.let { n -> alarms.firstOrNull { it.id == n.id } }
        val start = if (a != null && next != null && hasStrip(c)) AlarmPlan.sunriseStart(a, next) else null
        if (start == null || next == null || next.at <= now) return am.cancel(pi)
        exactWake(c, maxOf(start, now + 1000), pi)
    }

    /** A sunrise step: not an alarm the person sees, so not an alarm clock (it would show the wrong time) */
    private fun exactWake(c: Context, at: Long, pi: PendingIntent) {
        val am = c.getSystemService(AlarmManager::class.java)
        if (canExact(c)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    fun hasStrip(c: Context): Boolean = Store.json(c, Store.LIGHT).optString("address").isNotEmpty() && BleLight.allowed(c)

    /**
     * One sunrise step (on a receiver's thread): the strip at the look for now, then the next step
     * armed, until the alarm rings. Any failure (strip away, Bluetooth off) is skipped silently.
     */
    fun sunriseStep(c: Context, now: Long = System.currentTimeMillis()) {
        val next = armed(c) ?: return
        val a = find(c, next.id) ?: return
        val start = AlarmPlan.sunriseStart(a, next) ?: return
        if (now >= next.at + 60_000) return
        // Woken early (a clock change): wait for the start
        if (now < start - 60_000) return exactWake(c, start, sunriseIntent(c))
        val (level, white) = AlarmPlan.sunriseLook(now, start, next.at)
        val light = Store.json(c, Store.LIGHT)
        runCatching { BleLight.send(c, light.optString("address"), light.optString("name"), Elk.framesFor("white", "", level, white, 0, 0), 7000) }
        val following = System.currentTimeMillis() + AlarmPlan.SUNRISE_STEP_MS
        if (following < next.at + AlarmPlan.SUNRISE_STEP_MS && level < 100) exactWake(c, minOf(following, next.at), sunriseIntent(c))
    }
}

/** The alarm clock went off (ring, or the snooze is over), or a sunrise step is due. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            RING -> {
                val next = Alarms.armed(context) ?: return Alarms.sync(context)
                val r = Alarms.begin(context, next) ?: return
                AlarmService.ring(context, r)
            }
            SUNRISE -> {
                val pending = goAsync()
                Thread {
                    try { Alarms.sunriseStep(context.applicationContext) } finally { pending.finish() }
                }.start()
            }
        }
    }

    companion object {
        const val RING = "casa.mignon.beacon.ALARM_RING"
        const val SUNRISE = "casa.mignon.beacon.ALARM_SUNRISE"
    }
}
