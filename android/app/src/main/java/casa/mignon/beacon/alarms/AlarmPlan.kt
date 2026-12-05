package casa.mignon.beacon.alarms

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.random.Random

// Alarms as the web side keeps them ("beacon.alarms", web/src/lib/alarms.ts) and what the native side
// keeps about them ("beacon.alarmState": when each last rang, the snooze, the ringing now). Pure: no
// Android here, so the JVM tests cover the times (repeat days, DST), the one snooze, the code that
// stops an alarm without its tag and the 10-minute rule. The web side has the same next-ring maths.

data class Alarm(
    val id: String,
    val name: String,
    /** "07:00", local time */
    val time: String,
    /** 1 = Monday … 7 = Sunday; empty = once */
    val days: List<Int>,
    val enabled: Boolean,
    /** When it was saved or turned on: it never rings for a time before this (a once alarm rings at the first time after it) */
    val armed: Long,
    /** The tag that stops it ("04:A2:3B:…", as TagOps reads it) and the name shown on the ringing screen */
    val tagUid: String,
    val tagName: String,
    /** A content:// sound from the phone's alarm sounds; empty = the phone's default alarm */
    val sound: String,
    val soundName: String,
    val vibrate: Boolean,
    /** The light strip fades up for [sunriseMin] minutes before it rings */
    val sunrise: Boolean,
    val sunriseMin: Int,
    /** The volume it starts at and rises to, in % of the phone's loudest alarm volume, over [rampSec] */
    val volStart: Int = 5,
    val volEnd: Int = 100,
    val rampSec: Int = 60,
)

/** A snooze waiting: the alarm rings again at [until]; [ringMs] is how long it had rung before. */
data class Snooze(val id: String, val slot: Long, val until: Long, val ringMs: Long)

/**
 * The alarm ringing now: since when (this time), how long it rang before a snooze ([before]),
 * whether the snooze is used, and the code that stops it without the tag.
 */
data class Ringing(val id: String, val slot: Long, val since: Long, val before: Long, val snoozed: Boolean, val code: String)

data class AlarmState(
    /** id -> the time (the slot, not when it was stopped) it last rang for */
    val rang: Map<String, Long> = emptyMap(),
    val snooze: Snooze? = null,
    val ringing: Ringing? = null,
)

/** What to arm: the alarm, when it goes off, the time it stands for, and whether it's the snooze. */
data class Next(val id: String, val at: Long, val slot: Long, val snooze: Boolean)

object AlarmPlan {
    const val KEY = "beacon.alarms"
    const val STATE_KEY = "beacon.alarmState"
    /** One snooze, 10 minutes */
    const val SNOOZE_MS = 10 * 60_000L
    /** After 10 minutes of ringing a plain Stop shows */
    const val STOP_AFTER_MS = 10 * 60_000L
    /** Nobody stopped it in an hour (away, phone forgotten): it goes quiet */
    const val MAX_RING_MS = 60 * 60_000L
    /** A time missed by up to this (phone off, a late alarm) still rings; older ones are skipped */
    const val GRACE_MS = 10 * 60_000L
    /** Sunrise: one step every 30 s (each a short Bluetooth write) */
    const val SUNRISE_STEP_MS = 30_000L
    /** No letters that look alike (I and L and 1, O and Q and 0) */
    const val CODE_LETTERS = "ABCDEFGHJKMNPRSTUVWXYZ"
    const val CODE_LENGTH = 12

    // --- JSON ---------------------------------------------------------------------------------

    fun parse(json: String?): List<Alarm> {
        if (json.isNullOrBlank()) return emptyList()
        val a = try { JSONArray(json) } catch (e: Exception) { return emptyList() }
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id")
            if (id.isEmpty()) return@mapNotNull null
            val days = o.optJSONArray("days")?.let { d -> (0 until d.length()).map { d.optInt(it) }.filter { it in 1..7 } } ?: emptyList()
            Alarm(
                id = id,
                name = o.optString("name"),
                time = o.optString("time", "07:00"),
                days = days.distinct().sorted(),
                enabled = o.optBoolean("enabled", true),
                armed = o.optLong("armed", 0),
                tagUid = o.optString("tagUid"),
                tagName = o.optString("tagName"),
                sound = o.optString("sound"),
                soundName = o.optString("soundName"),
                vibrate = o.optBoolean("vibrate", true),
                sunrise = o.optBoolean("sunrise", false),
                sunriseMin = o.optInt("sunriseMin", 15).coerceIn(1, 60),
                volEnd = o.optInt("volEnd", 100).coerceIn(10, 100),
                volStart = o.optInt("volStart", 5).coerceIn(0, o.optInt("volEnd", 100).coerceIn(10, 100)),
                rampSec = o.optInt("rampSec", 60).coerceIn(0, 600),
            )
        }
    }

    fun parseState(json: String?): AlarmState {
        val o = try { JSONObject(json ?: "{}") } catch (e: Exception) { return AlarmState() }
        val rang = o.optJSONObject("rang")?.let { r -> r.keys().asSequence().associateWith { r.optLong(it) } } ?: emptyMap()
        val snooze = o.optJSONObject("snooze")?.let {
            Snooze(it.optString("id"), it.optLong("slot"), it.optLong("until"), it.optLong("ringMs"))
        }?.takeIf { it.id.isNotEmpty() }
        val ringing = o.optJSONObject("ringing")?.let {
            Ringing(it.optString("id"), it.optLong("slot"), it.optLong("since"), it.optLong("before"), it.optBoolean("snoozed"), it.optString("code"))
        }?.takeIf { it.id.isNotEmpty() }
        return AlarmState(rang, snooze, ringing)
    }

    fun stateToJson(s: AlarmState): String {
        val o = JSONObject().put("rang", JSONObject(s.rang))
        s.snooze?.let { o.put("snooze", JSONObject().put("id", it.id).put("slot", it.slot).put("until", it.until).put("ringMs", it.ringMs)) }
        s.ringing?.let {
            o.put(
                "ringing",
                JSONObject().put("id", it.id).put("slot", it.slot).put("since", it.since).put("before", it.before)
                    .put("snoozed", it.snoozed).put("code", it.code),
            )
        }
        return o.toString()
    }

    // --- When it rings ------------------------------------------------------------------------

    private fun localTime(time: String): LocalTime = try { LocalTime.parse(time) } catch (e: Exception) { LocalTime.of(7, 0) }

    /**
     * The first time strictly after [after] that falls on one of [days] (all days when empty) at
     * [time], local. A time in the DST gap (02:30 on the spring-forward night) moves forward by the
     * gap; on the fall-back night the earlier of the two 01:30s is taken.
     */
    fun nextSlot(after: Long, days: List<Int>, time: String, zone: ZoneId): Long {
        val lt = localTime(time)
        val on = days.ifEmpty { (1..7).toList() }
        val base = Instant.ofEpochMilli(after).atZone(zone).toLocalDate()
        for (i in 0..8) {
            val d = base.plusDays(i.toLong())
            val at = ZonedDateTime.of(d, lt, zone).toInstant().toEpochMilli()
            if (d.dayOfWeek.value in on && at > after) return at
        }
        return after + 7 * 86400_000L
    }

    /**
     * When [a] rings next (the slot), or null: off, or a once alarm already rung or missed. It never
     * rings for a time before it was armed, a time it already rang for, or a time missed by more
     * than [GRACE_MS] (a phone off overnight doesn't ring at 9 for 7 o'clock).
     */
    fun nextRing(a: Alarm, rang: Long?, now: Long, zone: ZoneId): Long? {
        if (!a.enabled) return null
        val floor = maxOf(rang ?: Long.MIN_VALUE, a.armed, now - GRACE_MS)
        if (a.days.isEmpty()) {
            val slot = nextSlot(a.armed, emptyList(), a.time, zone)
            return if (slot > floor) slot else null
        }
        return nextSlot(floor, a.days, a.time, zone)
    }

    /** A once alarm that has rung (or was missed): the web side shows it off. */
    fun spent(a: Alarm, rang: Long?, now: Long, zone: ZoneId): Boolean = a.enabled && a.days.isEmpty() && nextRing(a, rang, now, zone) == null

    /** The next thing to arm: the soonest alarm, or the snooze when it comes first. */
    fun plan(alarms: List<Alarm>, state: AlarmState, now: Long, zone: ZoneId): Next? {
        var best: Next? = null
        state.snooze?.let { s ->
            val a = alarms.firstOrNull { it.id == s.id }
            if (a != null && a.enabled) best = Next(s.id, s.until, s.slot, snooze = true)
        }
        for (a in alarms) {
            val slot = nextRing(a, state.rang[a.id], now, zone) ?: continue
            val b = best
            if (b == null || slot < b.at) best = Next(a.id, slot, slot, snooze = false)
        }
        return best
    }

    /** The snooze still holds only for an alarm that is still there and on. */
    fun keepSnooze(alarms: List<Alarm>, s: Snooze?): Snooze? = s?.takeIf { sn -> alarms.any { it.id == sn.id && it.enabled } }

    // --- Sunrise -----------------------------------------------------------------------------

    /** When the strip starts fading up for [next], or null (no sunrise, or a snooze). */
    fun sunriseStart(a: Alarm, next: Next): Long? = if (a.sunrise && !next.snooze) next.at - a.sunriseMin * 60_000L else null

    /**
     * The strip at [now] between [start] and [end]: brightness (1 to 100 %, slow at first as eyes
     * see it) and white (0 warm to 100 cool).
     */
    fun sunriseLook(now: Long, start: Long, end: Long): Pair<Int, Int> {
        val f = if (end <= start) 1.0 else ((now - start).toDouble() / (end - start)).coerceIn(0.0, 1.0)
        val level = maxOf(1, Math.round(100 * f * f).toInt())
        val white = Math.round(100 * f).toInt()
        return level to white
    }

    // --- Starting to ring --------------------------------------------------------------------

    /**
     * The alarm clock went off for [next]: the new state, and the ringing to show (null: nothing
     * rings, because another alarm already rings or this one is gone; the time still counts as rung).
     * Ringing again for the same time (the intent came twice) keeps the ringing as it is.
     */
    fun begin(st: AlarmState, next: Next, alarmExists: Boolean, now: Long, code: String): Pair<AlarmState, Ringing?> {
        val current = st.ringing
        if (current != null && current.id == next.id && current.slot == next.slot) return st to current
        val rang = st.rang + (next.id to next.slot)
        if (current != null || !alarmExists) return st.copy(rang = rang) to null
        val sn = st.snooze
        val r = if (next.snooze && sn != null && sn.id == next.id) ringAgain(sn, now, code)
        else Ringing(next.id, next.slot, now, 0, snoozed = false, code = code)
        return st.copy(ringing = r, snooze = null, rang = rang) to r
    }

    /** "22:23", the app's 24-hour clock whatever the phone's language */
    fun clock(ms: Long, zone: ZoneId): String {
        val t = Instant.ofEpochMilli(ms).atZone(zone)
        return "%02d:%02d".format(t.hour, t.minute)
    }

    // --- While it rings ----------------------------------------------------------------------

    /**
     * Player volume at [elapsed] ms of ringing, the alarm stream at its loudest: from [Alarm.volStart] %
     * to [Alarm.volEnd] % over [Alarm.rampSec], even steps to the ear (a 40 dB range, so 50 % sounds
     * half as loud as 100 %, not barely quieter).
     */
    fun rampVolume(elapsed: Long, a: Alarm): Float {
        val ramp = a.rampSec * 1000L
        val f = if (ramp <= 0) 1f else (elapsed.toFloat() / ramp).coerceIn(0f, 1f)
        return loudness((a.volStart + (a.volEnd - a.volStart) * f) / 100f)
    }

    /** [p] 0…1 of the loudest, to the player's linear gain: 0 is silent, then -40 dB … 0 dB */
    fun loudness(p: Float): Float = if (p <= 0f) 0f else Math.pow(10.0, (p.coerceAtMost(1f) - 1.0) * 2.0).toFloat()

    /** Still rising (the volume is updated often), or at its end (rarely) */
    fun rising(elapsed: Long, a: Alarm): Boolean = elapsed < a.rampSec * 1000L

    fun canSnooze(r: Ringing): Boolean = !r.snoozed

    /** How long it has rung in all, across the snooze. */
    /** A ringing with no service left behind (force-stopped): its alarm is gone, or it rang past the hour */
    fun stale(r: Ringing, alarmExists: Boolean, now: Long): Boolean = !alarmExists || rungFor(r, now) >= MAX_RING_MS

    fun rungFor(r: Ringing, now: Long): Long = r.before + (now - r.since).coerceAtLeast(0)

    /** The plain Stop button shows after 10 minutes of ringing. */
    fun stopAllowed(r: Ringing, now: Long): Boolean = rungFor(r, now) >= STOP_AFTER_MS

    /** Snoozed: the ringing ends, the snooze holds how long it rang. Null when the snooze is used. */
    fun snooze(r: Ringing, now: Long): Snooze? = if (!canSnooze(r)) null else Snooze(r.id, r.slot, now + SNOOZE_MS, rungFor(r, now))

    /** The snooze is over: ringing again, the snooze used, a new code. */
    fun ringAgain(s: Snooze, now: Long, code: String): Ringing = Ringing(s.id, s.slot, now, s.ringMs, snoozed = true, code = code)

    // --- The code (tag lost) -----------------------------------------------------------------

    fun newCode(random: Random = Random.Default): String = String(CharArray(CODE_LENGTH) { CODE_LETTERS[random.nextInt(CODE_LETTERS.length)] })

    /** Shown in three groups of four: "ABCD EFGH JKMN" */
    fun codeShown(code: String): String = code.chunked(4).joinToString(" ")

    /** Typed in any case, with or without spaces or dashes */
    fun codeMatches(typed: String, code: String): Boolean {
        val t = typed.uppercase().filter { it.isLetterOrDigit() }
        return code.isNotEmpty() && t == code.uppercase()
    }

    // --- The tag -----------------------------------------------------------------------------

    /** "04:a2:3b" and "04A23B" are the same tag */
    fun sameTag(a: String, b: String): Boolean {
        fun norm(s: String) = s.uppercase().filter { it.isLetterOrDigit() }
        return norm(a).isNotEmpty() && norm(a) == norm(b)
    }
}
