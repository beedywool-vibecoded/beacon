package casa.mignon.beacon

import android.content.Context
import casa.mignon.beacon.automation.StepResult
import org.json.JSONArray
import org.json.JSONObject

// Capacitor Preferences writes to SharedPreferences "CapacitorStorage" with the keys as given: the web
// side and the native side share them (web/src/lib/store.ts, library.ts). Each key has one writer:
// the web side writes what the person sets (automations, chores, the strip, the printer), the native
// side what happens (scans, runs, values, turns, chores done).
object Store {
    private const val FILE = "CapacitorStorage"
    const val SCANS = "beacon.scans"
    const val RUNS = "beacon.runs"
    const val VARS = "beacon.vars"
    const val TURNS = "beacon.turns"
    const val LIGHT = "beacon.light"
    const val PRINTER = "beacon.printer"
    const val THEME = "beacon.theme"

    private fun prefs(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun get(c: Context, key: String): String? = prefs(c).getString(key, null)

    fun put(c: Context, key: String, value: String) {
        prefs(c).edit().putString(key, value).apply()
    }

    fun json(c: Context, key: String): JSONObject = try { JSONObject(get(c, key) ?: "{}") } catch (e: Exception) { JSONObject() }

    /** Notes when a tag touched the phone with Beacon closed; the library shows it next time. */
    fun noteScan(c: Context, uid: String, at: Long = System.currentTimeMillis()) {
        if (uid.isEmpty()) return
        val o = json(c, SCANS)
        o.put(uid, at)
        // Keep the last 200 only: the map never grows without bound
        if (o.length() > 200) {
            val oldest = o.keys().asSequence().sortedBy { o.optLong(it) }.take(o.length() - 200).toList()
            oldest.forEach { o.remove(it) }
        }
        put(c, SCANS, o.toString())
    }

    fun vars(c: Context): MutableMap<String, String> {
        val o = json(c, VARS)
        return o.keys().asSequence().associateWith { o.optString(it) }.toMutableMap()
    }

    fun saveVars(c: Context, vars: Map<String, String>) = put(c, VARS, JSONObject(vars).toString())

    /** How many times an automation ran (its turns follow from it); counts the new run. */
    fun countRun(c: Context, id: String): Int {
        val o = json(c, TURNS)
        val before = o.optInt(id, 0)
        o.put(id, before + 1)
        put(c, TURNS, o.toString())
        return before
    }

    /** Adds a run to the log (newest first, the last 50). */
    @Synchronized
    fun logRun(c: Context, id: String, name: String, source: String, turn: Int, results: List<StepResult>): JSONObject {
        val old = try { JSONArray(get(c, RUNS) ?: "[]") } catch (e: Exception) { JSONArray() }
        val steps = JSONArray().apply { results.forEach { put(it.toJson()) } }
        val run = JSONObject()
            .put("at", System.currentTimeMillis()).put("id", id).put("name", name).put("source", source)
            .put("turn", turn).put("ok", results.none { it.result == "failed" }).put("steps", steps)
        val out = JSONArray().put(run)
        for (i in 0 until minOf(old.length(), 49)) out.put(old.opt(i))
        put(c, RUNS, out.toString())
        return run
    }
}
