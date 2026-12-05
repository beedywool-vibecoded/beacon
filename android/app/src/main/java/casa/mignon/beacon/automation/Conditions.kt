package casa.mignon.beacon.automation

import java.time.LocalTime
import java.time.ZonedDateTime

/** What conditions read from the phone (the Android side answers; tests pass a fake). */
interface Sensors {
    fun now(): ZonedDateTime
    /** The Wi-Fi network's name, null when not on Wi-Fi or Android hides it (no location) */
    fun wifiSsid(): String?
    fun battery(): Int
    fun charging(): Boolean
    fun headphones(): Boolean
    fun dndOn(): Boolean
}

object Conditions {
    fun all(conds: List<Cond>, any: Boolean, sensors: Sensors, value: (String) -> String?): Boolean {
        if (conds.isEmpty()) return true
        return if (any) conds.any { holds(it, sensors, value) } else conds.all { holds(it, sensors, value) }
    }

    fun holds(c: Cond, s: Sensors, value: (String) -> String?): Boolean = when (c.type) {
        "time" -> inRange(s.now().toLocalTime(), parse(c.from), parse(c.to))
        "days" -> s.now().dayOfWeek.value in c.days
        "wifi" -> (s.wifiSsid()?.trim('"')?.equals(c.ssid.trim(), ignoreCase = true) == true) == c.isTrue
        "battery" -> if (c.op == "above") s.battery() > c.level else s.battery() < c.level
        "charging" -> s.charging() == c.isTrue
        "headphones" -> s.headphones() == c.isTrue
        "dnd" -> s.dndOn() == c.isTrue
        "var" -> compare(value(c.name) ?: "", c.op, Template.fill(c.value, value))
        else -> true
    }

    /** From inclusive, to exclusive; a range crossing midnight (22:00 to 07:00) wraps. */
    fun inRange(t: LocalTime, from: LocalTime?, to: LocalTime?): Boolean {
        if (from == null || to == null) return true
        return if (from <= to) t >= from && t < to else t >= from || t < to
    }

    fun compare(a: String, op: String, b: String): Boolean {
        val x = a.trim().toDoubleOrNull(); val y = b.trim().toDoubleOrNull()
        return when (op) {
            "!=" -> if (x != null && y != null) x != y else !a.equals(b, ignoreCase = true)
            "<" -> x != null && y != null && x < y
            ">" -> x != null && y != null && x > y
            "contains" -> a.contains(b, ignoreCase = true)
            else -> if (x != null && y != null) x == y else a.equals(b, ignoreCase = true)
        }
    }

    private fun parse(t: String): LocalTime? = try { LocalTime.parse(t) } catch (e: Exception) { null }
}
