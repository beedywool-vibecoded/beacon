package casa.mignon.beacon.automation

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import casa.mignon.beacon.Store
import org.json.JSONObject

/**
 * Runs an automation on its own thread: picks the turn, fills the values, runs the engine, saves the
 * remembered values and the run log. A wait longer than the engine's inline limit suspends the run:
 * its place is saved and ONE alarm resumes it ([ResumeReceiver]); nothing runs meanwhile.
 */
object Runner {
    /** Native-only state (not shared with the web side): runs waiting for their alarm */
    private const val FILE = "beacon.native"

    class Done(val ok: Boolean, val log: JSONObject?, val waiting: Boolean)

    fun run(
        c: Context,
        a: Automation,
        source: String,
        foreground: Boolean,
        tag: Map<String, String> = emptyMap(),
        turn: Int? = null,
        done: (Done) -> Unit,
    ) {
        Thread {
            val before = Store.countRun(c, a.id)
            val index = (turn ?: Turns.index(before, a.turns.size)).coerceIn(0, (a.turns.size - 1).coerceAtLeast(0))
            val run = tag.toMutableMap()
            run["runs"] = (before + 1).toString()
            run["turn"] = (index + 1).toString()
            done(go(c, a, index, source, foreground, run, null, 30_000))
        }.apply { name = "automation" }.start()
    }

    /** Goes on with a run after its long wait (from the alarm, Beacon not in front). */
    fun resume(c: Context, runId: String, maxInline: Long): Done {
        val prefs = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val saved = prefs.getString("wait.$runId", null)?.let { runCatching { JSONObject(it) }.getOrNull() }
        prefs.edit().remove("wait.$runId").apply()
        saved ?: return Done(false, null, false)
        val a = Steps.parseAll(Store.get(c, Steps.KEY)).firstOrNull { it.id == saved.optString("id") } ?: return Done(false, null, false)
        val index = saved.optInt("turn")
        if (index !in a.turns.indices) return Done(false, null, false)
        val runVals = saved.optJSONObject("run")?.let { o -> o.keys().asSequence().associateWith { o.optString(it) } }.orEmpty().toMutableMap()
        return go(c, a, index, "resume", false, runVals, Pos.listFromJson(saved.optJSONArray("path")), maxInline)
    }

    private fun go(
        c: Context, a: Automation, index: Int, source: String, foreground: Boolean,
        run: MutableMap<String, String>, resume: List<Pos>?, maxInline: Long,
    ): Done {
        val ctx = RunContext(AndroidSensors(c), Store.vars(c), run)
        val engine = Engine(AndroidEffects(c, foreground), ctx, a.onError, maxInline)
        val flow = engine.run(a.turns.getOrElse(index) { emptyList() }, resume)
        Store.saveVars(c, ctx.vars)
        var waiting = false
        if (flow is Flow.Suspend) {
            waiting = true
            suspend(c, a, index, ctx.run, flow)
            val at = java.time.LocalTime.now().plusSeconds(flow.ms / 1000).withSecond(0).withNano(0)
            engine.results += StepResult("", "wait", "ok", "Goes on at $at")
        }
        val log = Store.logRun(c, a.id, a.name, source, index + 1, engine.results)
        return Done(engine.results.none { it.result == "failed" }, log, waiting)
    }

    private fun suspend(c: Context, a: Automation, index: Int, run: Map<String, String>, f: Flow.Suspend) {
        // Values of this run only, minus the tag's contents (a popup of them after hours makes no sense)
        val keep = JSONObject(run.filterKeys { it != "tag.rows" })
        val runId = Integer.toHexString((a.id + System.nanoTime()).hashCode())
        val state = JSONObject().put("id", a.id).put("turn", index).put("run", keep).put("path", Pos.listToJson(f.path))
        c.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString("wait.$runId", state.toString()).apply()
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            c, runId.hashCode(), Intent(c, ResumeReceiver::class.java).putExtra(ResumeReceiver.EXTRA_RUN, runId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val at = System.currentTimeMillis() + f.ms
        // On time when Android allows exact alarms, else within Android's window (a few minutes late at most)
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }
}

/** A long wait is over: the run goes on here (a few seconds at most; longer waits suspend again). */
class ResumeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_RUN) ?: return
        val pending = goAsync()
        Thread {
            try { Runner.resume(context.applicationContext, id, 5_000) } finally { pending.finish() }
        }.start()
    }

    companion object {
        const val EXTRA_RUN = "casa.mignon.beacon.RESUME"
    }
}
