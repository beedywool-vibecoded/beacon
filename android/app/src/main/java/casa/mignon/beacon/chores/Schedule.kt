package casa.mignon.beacon.chores

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

// Chores as the web side keeps them ("beacon.chores", web/src/lib/chores.ts) and when they are due.
// The maths is the same as chores.ts (both tested on the same cases): every N hours (real hours),
// every N days (the same local time N days later, whatever DST does), or fixed days at a time, where
// doing it up to 12 h early covers that time.

data class Chore(
    val id: String,
    val key: String,
    val name: String,
    val icon: String,
    /** "every" or "weekly" */
    val kind: String,
    val every: Int,
    /** "hours" or "days" */
    val unit: String,
    /** 1 = Monday … 7 = Sunday */
    val days: List<Int>,
    val time: String,
    val created: Long,
)

object Schedule {
    const val KEY = "beacon.chores"
    const val DONE_KEY = "beacon.choreDone"
    const val EARLY_MS = 12 * 3600_000L

    fun parse(json: String?): List<Chore> {
        if (json.isNullOrBlank()) return emptyList()
        val a = try { JSONArray(json) } catch (e: Exception) { return emptyList() }
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val s = o.optJSONObject("schedule") ?: JSONObject()
            val days = s.optJSONArray("days")?.let { d -> (0 until d.length()).map { d.optInt(it) } } ?: emptyList()
            val id = o.optString("id")
            if (id.isEmpty()) null else Chore(
                id, o.optString("key"), o.optString("name"), o.optString("icon"),
                s.optString("kind", "every"), s.optInt("every", 1), s.optString("unit", "days"), days,
                s.optString("time", "20:00"), o.optLong("created", 0),
            )
        }
    }

    /** { id: [ms…] }, oldest first. */
    fun parseDone(json: String?): MutableMap<String, MutableList<Long>> {
        val out = mutableMapOf<String, MutableList<Long>>()
        val o = try { JSONObject(json ?: "{}") } catch (e: Exception) { return out }
        for (k in o.keys()) {
            val a = o.optJSONArray(k) ?: continue
            out[k] = (0 until a.length()).map { a.optLong(it) }.toMutableList()
        }
        return out
    }

    fun doneToJson(m: Map<String, List<Long>>): String = JSONObject().apply { m.forEach { (k, v) -> put(k, JSONArray(v.takeLast(30))) } }.toString()

    fun nextSlot(t: Long, days: List<Int>, time: String, zone: ZoneId): Long {
        val lt = try { LocalTime.parse(time) } catch (e: Exception) { LocalTime.of(20, 0) }
        val base = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
        for (i in 0..7) {
            val d = base.plusDays(i.toLong())
            // atStartOfDay + time through ZonedDateTime.of: a time in the DST gap moves forward
            val at = ZonedDateTime.of(d, lt, zone)
            if (d.dayOfWeek.value in days && at.toInstant().toEpochMilli() > t) return at.toInstant().toEpochMilli()
        }
        return t + 7 * 86400_000L
    }

    fun dueAt(c: Chore, lastDone: Long?, zone: ZoneId = ZoneId.systemDefault()): Long {
        val last = lastDone ?: c.created
        if (c.kind == "every") {
            val n = c.every.coerceAtLeast(1).toLong()
            if (c.unit == "hours") return last + n * 3600_000L
            return Instant.ofEpochMilli(last).atZone(zone).plusDays(n).toInstant().toEpochMilli()
        }
        if (c.days.isEmpty()) return Long.MAX_VALUE
        val next = nextSlot(last, c.days, c.time, zone)
        return if (lastDone != null && next - last < EARLY_MS) nextSlot(next, c.days, c.time, zone) else next
    }

    /** The chores due at `now` and the time the next not-yet-due one falls due (null: none). */
    fun plan(chores: List<Chore>, done: Map<String, List<Long>>, now: Long, zone: ZoneId = ZoneId.systemDefault()): Pair<List<Chore>, Long?> {
        val due = mutableListOf<Chore>()
        var next: Long? = null
        for (c in chores) {
            val at = dueAt(c, done[c.id]?.lastOrNull(), zone)
            if (at <= now) due += c else if (at != Long.MAX_VALUE && (next == null || at < next)) next = at
        }
        return due to next
    }
}
