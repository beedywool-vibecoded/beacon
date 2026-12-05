package casa.mignon.beacon.automation

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

// The automations the web side keeps in Preferences ("beacon.automations", web/src/lib/actions.ts):
// read here by the automation activity, with Beacon's UI never started. Field names are a contract
// with actions.ts.

data class Action(val type: String, val params: Map<String, String>) {
    fun str(name: String) = params[name].orEmpty()
}

data class Automation(val id: String, val key: String, val name: String, val actions: List<Action>)

object Automations {
    const val KEY = "beacon.automations"
    val TYPES = setOf("open_app", "open_url", "wifi", "bluetooth", "dnd", "flashlight", "ringer", "volume", "intent", "shield")

    /** Every automation in the stored JSON; broken entries and unknown actions are skipped. */
    fun parse(json: String?): List<Automation> {
        if (json.isNullOrBlank()) return emptyList()
        val arr = try { JSONArray(json) } catch (e: Exception) { return emptyList() }
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id"); val key = o.optString("key")
            if (id.isEmpty() || key.isEmpty()) return@mapNotNull null
            val acts = o.optJSONArray("actions") ?: JSONArray()
            Automation(id, key, o.optString("name"), (0 until acts.length()).mapNotNull { j -> action(acts.optJSONObject(j)) })
        }
    }

    private fun action(o: JSONObject?): Action? {
        val type = o?.optString("type") ?: return null
        if (type !in TYPES) return null
        val params = mutableMapOf<String, String>()
        for (k in o.keys()) if (k != "type") params[k] = o.opt(k)?.toString().orEmpty()
        return Action(type, params)
    }

    /** The automation a tag's id and key point to: the key must match (compared in constant time). */
    fun find(list: List<Automation>, id: String, key: String): Automation? {
        val a = list.firstOrNull { it.id == id } ?: return null
        return if (MessageDigest.isEqual(a.key.toByteArray(), key.toByteArray())) a else null
    }

    /** The actions sent by the UI's "Try it now" (the same shapes, one array). */
    fun parseActions(json: String): List<Action> {
        val arr = try { JSONArray(json) } catch (e: Exception) { return emptyList() }
        return (0 until arr.length()).mapNotNull { action(arr.optJSONObject(it)) }
    }

    /** Volume level 0..100 as a step of a stream that has `max` steps. */
    fun volumeStep(level: Int, max: Int): Int = Math.round(level.coerceIn(0, 100) / 100f * max).coerceIn(0, max)
}
