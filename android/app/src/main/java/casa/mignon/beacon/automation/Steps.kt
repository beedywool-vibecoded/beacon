package casa.mignon.beacon.automation

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

// The automations the web side keeps in Preferences ("beacon.automations", web/src/lib/actions.ts and
// steps.ts): read here by the automation activity, with Beacon's UI never started. Field names are a
// contract with those files. 0.1 automations ("actions") are read too and turned into steps.

/** One step: its type and its JSON fields (read through the helpers). */
class Step(val id: String, val type: String, val o: JSONObject) {
    fun str(k: String, d: String = ""): String = if (o.has(k) && !o.isNull(k)) o.opt(k)?.toString() ?: d else d
    fun int(k: String, d: Int = 0): Int = o.opt(k)?.let { (it as? Number)?.toInt() ?: it.toString().toDoubleOrNull()?.toInt() } ?: d
    fun bool(k: String, d: Boolean = false): Boolean = o.opt(k)?.let { it as? Boolean ?: (it.toString() == "true") } ?: d
    fun has(k: String) = o.has(k) && !o.isNull(k)
    fun list(k: String): List<Step> = Steps.parseList(o.optJSONArray(k))
    fun strings(k: String): List<String> = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
    fun objects(k: String): List<JSONObject> = o.optJSONArray(k)?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } } ?: emptyList()
    val conds: List<Cond> get() = Steps.parseConds(o.optJSONArray("conds"))
    val whenConds: List<Cond> get() = Steps.parseConds(o.optJSONArray("when"))
    /** "stop", "continue" or null (the automation's choice) */
    val onError: String? get() = str("onError").ifEmpty { null }
}

/** A condition of an "Only if…" step or a step's More options. */
data class Cond(
    val type: String,
    val from: String = "",
    val to: String = "",
    val days: List<Int> = emptyList(),
    val ssid: String = "",
    val op: String = "",
    val level: Int = 0,
    val isTrue: Boolean = true,
    val name: String = "",
    val value: String = "",
)

data class Automation(
    val id: String,
    val key: String,
    val name: String,
    val icon: String,
    /** One list per tap: several take turns */
    val turns: List<List<Step>>,
    /** "none", "notification" or "popup" */
    val confirm: String,
    /** "stop" or "continue" */
    val onError: String,
)

object Steps {
    /** Step types Beacon had and removed (printing, 0.2.0 only): a stored one is skipped, said in the run log */
    val REMOVED = setOf("print_file", "print_page")
    const val GONE_NOTE = "This step isn't available anymore"

    const val KEY = "beacon.automations"

    fun parseAll(json: String?): List<Automation> {
        if (json.isNullOrBlank()) return emptyList()
        val arr = try { JSONArray(json) } catch (e: Exception) { return emptyList() }
        return (0 until arr.length()).mapNotNull { parseAutomation(arr.optJSONObject(it)) }
    }

    fun parseAutomation(o: JSONObject?): Automation? {
        o ?: return null
        val id = o.optString("id"); val key = o.optString("key")
        if (id.isEmpty() || key.isEmpty()) return null
        val turns = o.optJSONArray("turns")?.let { t -> (0 until t.length()).map { parseList(t.optJSONArray(it)) } }
            ?.takeIf { it.isNotEmpty() }
            ?: listOf(parseList(migrate(o.optJSONArray("actions"))))
        return Automation(
            id, key, o.optString("name"), o.optString("icon", "bolt"), turns,
            o.optString("confirm", "none").ifEmpty { "none" },
            if (o.optString("onError") == "stop") "stop" else "continue",
        )
    }

    fun parseList(a: JSONArray?): List<Step> {
        a ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val type = o.optString("type")
            if (type.isEmpty()) null else Step(o.optString("id").ifEmpty { "s$i" }, type, o)
        }
    }

    fun parseConds(a: JSONArray?): List<Cond> {
        a ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val days = o.optJSONArray("days")?.let { d -> (0 until d.length()).map { d.optInt(it) } } ?: emptyList()
            Cond(
                o.optString("type"), o.optString("from"), o.optString("to"), days, o.optString("ssid"), o.optString("op"),
                o.optInt("level", 0), o.optBoolean("is", true), o.optString("name"), o.optString("value"),
            )
        }
    }

    /** 0.1 actions as 0.2 steps (the web side does the same on load, web/src/lib/actions.ts). */
    fun migrate(actions: JSONArray?): JSONArray {
        val out = JSONArray()
        actions ?: return out
        for (i in 0 until actions.length()) {
            val a = actions.optJSONObject(i) ?: continue
            val s = JSONObject().put("id", "a$i")
            when (val t = a.optString("type")) {
                "open_app" -> s.put("type", "open_app").put("package", a.optString("package")).put("label", a.optString("label"))
                "open_url" -> s.put("type", "open_url").put("url", a.optString("url"))
                "wifi", "bluetooth" -> s.put("type", "panel").put("panel", t)
                "dnd", "flashlight", "ringer", "shield" -> s.put("type", t).put("mode", a.optString("mode"))
                "volume" -> s.put("type", "volume").put("stream", a.optString("stream", "media")).put("level", a.optString("level", "50").toDoubleOrNull()?.toInt() ?: 50)
                "intent" -> s.put("type", "open_url").put("url", a.optString("uri")).put("package", a.optString("package"))
                else -> continue
            }
            out.put(s)
        }
        return out
    }

    /** The automation a tag's id and key point to: the key must match (compared in constant time). */
    fun find(list: List<Automation>, id: String, key: String): Automation? {
        val a = list.firstOrNull { it.id == id } ?: return null
        return if (MessageDigest.isEqual(a.key.toByteArray(), key.toByteArray())) a else null
    }

    /** Volume level 0..100 as a step of a stream that has `max` steps. */
    fun volumeStep(level: Int, max: Int): Int = Math.round(level.coerceIn(0, 100) / 100f * max).coerceIn(0, max)
}
