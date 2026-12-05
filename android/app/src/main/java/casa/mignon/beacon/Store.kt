package casa.mignon.beacon

import android.content.Context
import org.json.JSONObject

// Capacitor Preferences writes to SharedPreferences "CapacitorStorage" with the keys as given: the web
// side and the native side share them (web/src/lib/store.ts, library.ts).
object Store {
    private const val FILE = "CapacitorStorage"
    const val SCANS = "beacon.scans"

    private fun prefs(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun get(c: Context, key: String): String? = prefs(c).getString(key, null)

    /** Notes when a tag touched the phone with Beacon closed; the library shows it next time. */
    fun noteScan(c: Context, uid: String, at: Long = System.currentTimeMillis()) {
        if (uid.isEmpty()) return
        val o = try { JSONObject(get(c, SCANS) ?: "{}") } catch (e: Exception) { JSONObject() }
        o.put(uid, at)
        // Keep the last 200 only: the map never grows without bound
        if (o.length() > 200) {
            val oldest = o.keys().asSequence().sortedBy { o.optLong(it) }.take(o.length() - 200).toList()
            oldest.forEach { o.remove(it) }
        }
        prefs(c).edit().putString(SCANS, o.toString()).apply()
    }
}
