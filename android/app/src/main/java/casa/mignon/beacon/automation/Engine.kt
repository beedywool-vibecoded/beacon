package casa.mignon.beacon.automation

import org.json.JSONArray
import org.json.JSONObject
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** What a step did, for the run log. */
data class StepResult(val id: String, val type: String, val result: String, val note: String? = null) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("type", type).put("result", result).apply { note?.let { put("note", it) } }
}

/** What an effect answers: done (maybe with a note) or not. Throwing counts as failed too. */
data class Outcome(val ok: Boolean, val note: String? = null, val skipped: Boolean = false) {
    companion object {
        val OK = Outcome(true)
        fun fail(note: String) = Outcome(false, note)
        /** A step type this version doesn't have (removed, or from a newer Beacon): passed over, never a failure */
        val GONE = Outcome(true, Steps.GONE_NOTE, skipped = true)
    }
}

/** The Android side of the steps (phone, apps, show, lights…); tests pass a fake. */
interface Effects {
    /** Does one step that isn't logic. May block (Bluetooth, a web request); runs on the engine's thread. */
    fun perform(step: Step, ctx: RunContext): Outcome
    fun sleep(ms: Long)
}

/** Where a run is in the step tree: the index in a list, and for a container which list and pass. */
data class Pos(val index: Int, val branch: String = "", val iter: Int = 0) {
    fun toJson(): JSONObject = JSONObject().put("i", index).put("b", branch).put("n", iter)
    companion object {
        fun listToJson(p: List<Pos>) = JSONArray().apply { p.forEach { put(it.toJson()) } }
        fun listFromJson(a: JSONArray?): List<Pos> = a?.let { (0 until it.length()).mapNotNull { i -> it.optJSONObject(i) } }
            ?.map { Pos(it.optInt("i"), it.optString("b"), it.optInt("n")) } ?: emptyList()
    }
}

sealed class Flow {
    object Next : Flow()
    object Stop : Flow()
    /** A long wait: the run goes on from `path` (the wait step itself) after `ms`, from an alarm */
    data class Suspend(val path: List<Pos>, val ms: Long) : Flow()
}

/**
 * Values steps read and write. `vars` are remembered between runs ("Remember a value"); `run` holds
 * this run's own (the tag, the turn, the last web answer).
 */
class RunContext(val sensors: Sensors, val vars: MutableMap<String, String>, val run: MutableMap<String, String> = mutableMapOf()) {
    fun lookup(name: String): String? {
        run[name]?.let { return it }
        if (name.startsWith("http.json.")) return run["http.body"]?.let { Template.jsonPath(it, name.removePrefix("http.json.")) }
        vars[name]?.let { return it }
        val now = sensors.now()
        return when (name) {
            "time" -> now.format(DateTimeFormatter.ofPattern("HH:mm"))
            "date" -> now.toLocalDate().toString()
            "day" -> now.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
            "battery" -> sensors.battery().toString()
            else -> null
        }
    }

    fun text(s: String): String = Template.fill(s, ::lookup)
}

/**
 * Runs steps in order: waits, "Only if…" with otherwise, repeats, remembered values and "Stop here"
 * are handled here; everything else goes to [Effects]. A failed step stops the run or not (the
 * step's choice, else the automation's). A wait over [maxInline] ms suspends the run: the caller
 * arms one alarm and resumes from the returned path.
 */
class Engine(
    private val effects: Effects,
    private val ctx: RunContext,
    private val onError: String,
    private val maxInline: Long = 30_000,
) {
    val results = mutableListOf<StepResult>()
    private var budget = 2000

    fun run(list: List<Step>, resume: List<Pos>? = null): Flow = runList(list, emptyList(), resume?.takeIf { it.isNotEmpty() })

    private fun runList(list: List<Step>, path: List<Pos>, resume: List<Pos>?): Flow {
        var i = resume?.first()?.index ?: 0
        var res = resume
        while (i < list.size) {
            val s = list[i]
            val flow = if (res != null) {
                val head = res.first(); val rest = res.drop(1); res = null
                if (rest.isEmpty()) {
                    results += StepResult(s.id, s.type, "ok", "Waited")
                    Flow.Next
                } else resumeInto(s, path, head, rest)
            } else step(s, path + Pos(i))
            if (flow != Flow.Next) return flow
            i++
        }
        return Flow.Next
    }

    private fun resumeInto(s: Step, path: List<Pos>, head: Pos, rest: List<Pos>): Flow = when (s.type) {
        "if" -> runList(s.list(head.branch), path + head, rest)
        "repeat" -> {
            var f = runList(s.list("steps"), path + head, rest)
            var n = head.iter + 1
            while (f == Flow.Next && n < s.int("times", 1).coerceIn(1, 100)) {
                f = runList(s.list("steps"), path + Pos(head.index, "steps", n), null); n++
            }
            f
        }
        else -> Flow.Next
    }

    private fun step(s: Step, here: List<Pos>): Flow {
        if (--budget < 0) {
            results += StepResult(s.id, s.type, "failed", "Too many steps")
            return Flow.Stop
        }
        if (!Conditions.all(s.whenConds, s.bool("whenAny"), ctx.sensors, ctx::lookup)) {
            results += StepResult(s.id, s.type, "skipped")
            return Flow.Next
        }
        if (s.type in Steps.REMOVED) {
            results += StepResult(s.id, s.type, "skipped", Steps.GONE_NOTE)
            return Flow.Next
        }
        return when (s.type) {
            "stop" -> {
                results += StepResult(s.id, s.type, "ok")
                Flow.Stop
            }
            "wait" -> {
                val ms = s.int("seconds", 1).coerceIn(1, 7 * 86400) * 1000L
                if (ms <= maxInline) {
                    effects.sleep(ms)
                    results += StepResult(s.id, s.type, "ok")
                    Flow.Next
                } else Flow.Suspend(here, ms)
            }
            "if" -> {
                val yes = Conditions.all(s.conds, s.bool("any"), ctx.sensors, ctx::lookup)
                results += StepResult(s.id, s.type, "ok", if (yes) "Yes" else "No")
                val branch = if (yes) "then" else "else"
                val last = here.last()
                runList(s.list(branch), here.dropLast(1) + Pos(last.index, branch), null)
            }
            "repeat" -> {
                results += StepResult(s.id, s.type, "ok")
                val last = here.last()
                var f: Flow = Flow.Next
                for (n in 0 until s.int("times", 1).coerceIn(1, 100)) {
                    f = runList(s.list("steps"), here.dropLast(1) + Pos(last.index, "steps", n), null)
                    if (f != Flow.Next) break
                }
                f
            }
            "set_var" -> {
                setVar(s)
                results += StepResult(s.id, s.type, "ok")
                Flow.Next
            }
            else -> effect(s)
        }
    }

    private fun effect(s: Step): Flow {
        val out = try {
            effects.perform(s, ctx)
        } catch (e: SecurityException) {
            Outcome.fail("Not allowed")
        } catch (e: Exception) {
            Outcome.fail(e.message?.takeIf { it.length < 120 } ?: "Failed")
        }
        results += StepResult(s.id, s.type, if (out.skipped) "skipped" else if (out.ok) "ok" else "failed", out.note)
        if (!out.ok && (s.onError ?: onError) == "stop") return Flow.Stop
        return Flow.Next
    }

    private fun setVar(s: Step) {
        val name = s.str("name").trim()
        if (name.isEmpty()) return
        val value = ctx.text(s.str("value"))
        val cur = ctx.vars[name]
        when (s.str("op", "set")) {
            "add", "subtract" -> {
                val a = cur?.toDoubleOrNull() ?: 0.0
                val b = value.toDoubleOrNull() ?: 1.0
                val r = if (s.str("op") == "add") a + b else a - b
                ctx.vars[name] = if (r == Math.floor(r)) r.toLong().toString() else r.toString()
            }
            "toggle" -> ctx.vars[name] = if (cur?.lowercase() in setOf("yes", "true", "1", "on")) "no" else "yes"
            "clear" -> ctx.vars.remove(name)
            else -> ctx.vars[name] = value
        }
    }
}

/** Which list of steps a tap runs, given how many times the automation ran before. */
object Turns {
    fun index(runsBefore: Int, turns: Int): Int = if (turns <= 1) 0 else Math.floorMod(runsBefore, turns)
}
