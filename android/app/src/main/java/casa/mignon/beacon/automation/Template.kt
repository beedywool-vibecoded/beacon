package casa.mignon.beacon.automation

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/**
 * {name} in a step's text: the time, the date, the battery, a remembered value, the tag, the last
 * web answer ({http.json.main.temp} reads into it). Only known names are replaced: a JSON body like
 * {"on": true} stays as it is, and a misspelt name shows as typed.
 */
object Template {
    private val NAME = Regex("\\{([A-Za-z_][A-Za-z0-9_.\\-]*)\\}")

    fun fill(text: String, lookup: (String) -> String?): String =
        NAME.replace(text) { m -> lookup(m.groupValues[1]) ?: m.value }

    /** A value inside a JSON text by a dotted path ("main.temp", "items.0.name"); null when absent. */
    fun jsonPath(body: String, path: String): String? {
        var cur: Any? = try { JSONTokener(body).nextValue() } catch (e: Exception) { return null }
        for (part in path.split('.').filter { it.isNotEmpty() }) {
            cur = when (cur) {
                is JSONObject -> if (cur.has(part)) cur.opt(part) else return null
                is JSONArray -> part.toIntOrNull()?.let { if (it in 0 until cur.length()) cur.opt(it) else null } ?: return null
                else -> return null
            }
        }
        return when (cur) {
            null, JSONObject.NULL -> null
            is Double -> if (cur == Math.floor(cur) && !cur.isInfinite()) cur.toLong().toString() else cur.toString()
            // Android's org.json reads 21.0 as a Double, the JVM tests' as a BigDecimal: both show "21"
            is java.math.BigDecimal -> cur.stripTrailingZeros().toPlainString()
            else -> cur.toString()
        }
    }
}
