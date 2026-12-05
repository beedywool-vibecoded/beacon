package casa.mignon.beacon

import casa.mignon.beacon.alarms.Alarm
import casa.mignon.beacon.alarms.AlarmPlan
import casa.mignon.beacon.alarms.AlarmState
import casa.mignon.beacon.alarms.Ringing
import casa.mignon.beacon.alarms.Snooze
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random

// The same next-ring cases as web/src/lib/alarms.test.ts: both sides agree on when an alarm rings.
// 2026-12-05 is a Saturday, 2026-12-07 a Monday; Paris springs forward on 2026-03-29 (02:00 -> 03:00)
// and falls back on 2026-10-25 (03:00 -> 02:00).
class AlarmPlanTest {
    private val paris = ZoneId.of("Europe/Paris")
    private fun at(s: String) = LocalDateTime.parse(s).atZone(paris).toInstant().toEpochMilli()
    private fun alarm(time: String = "07:00", days: List<Int> = emptyList(), armed: Long = at("2026-12-05T12:00:00"), enabled: Boolean = true, id: String = "a") =
        Alarm(id, "", time, days, enabled, armed, "04:A2", "Kitchen", "", "", true, false, 15)

    @Test fun onceRingsAtTheFirstTimeAfterArmed() {
        val a = alarm()
        assertEquals(at("2026-12-06T07:00:00"), AlarmPlan.nextRing(a, null, at("2026-12-05T12:00:00"), paris))
        // Armed before 7 the same day: today
        val early = alarm(armed = at("2026-12-05T06:00:00"))
        assertEquals(at("2026-12-05T07:00:00"), AlarmPlan.nextRing(early, null, at("2026-12-05T06:00:00"), paris))
    }

    @Test fun onceIsSpentAfterItRang() {
        val a = alarm()
        val slot = at("2026-12-06T07:00:00")
        assertNull(AlarmPlan.nextRing(a, slot, at("2026-12-06T07:05:00"), paris))
        assertTrue(AlarmPlan.spent(a, slot, at("2026-12-06T07:05:00"), paris))
    }

    @Test fun aMissedTimeRingsWithinTheGraceOnly() {
        val a = alarm()
        // Phone off at 7, back on at 7:05: it rings now (the time is in the past, AlarmManager fires at once)
        assertEquals(at("2026-12-06T07:00:00"), AlarmPlan.nextRing(a, null, at("2026-12-06T07:05:00"), paris))
        // Back on at 9: skipped
        assertNull(AlarmPlan.nextRing(a, null, at("2026-12-06T09:00:00"), paris))
        val weekdays = alarm(days = listOf(1, 2, 3, 4, 5))
        assertEquals(at("2026-12-08T07:00:00"), AlarmPlan.nextRing(weekdays, null, at("2026-12-07T09:00:00"), paris))
    }

    @Test fun repeatDaysSkipOtherDays() {
        // Saturday noon, weekdays: Monday
        val a = alarm(days = listOf(1, 2, 3, 4, 5))
        assertEquals(at("2026-12-07T07:00:00"), AlarmPlan.nextRing(a, null, at("2026-12-05T12:00:00"), paris))
        // After Monday's rang: Tuesday
        assertEquals(at("2026-12-08T07:00:00"), AlarmPlan.nextRing(a, at("2026-12-07T07:00:00"), at("2026-12-07T07:01:00"), paris))
        // Friday after it rang: next Monday
        assertEquals(at("2026-12-14T07:00:00"), AlarmPlan.nextRing(a, at("2026-12-11T07:00:00"), at("2026-12-11T07:30:00"), paris))
    }

    @Test fun savedJustAfterItsTimeWaitsForTheNextDay() {
        // Made at 7:05 for 7:00 every day: not at once, tomorrow
        val a = alarm(days = (1..7).toList(), armed = at("2026-12-05T07:05:00"))
        assertEquals(at("2026-12-06T07:00:00"), AlarmPlan.nextRing(a, null, at("2026-12-05T07:05:00"), paris))
    }

    @Test fun offNeverRings() {
        assertNull(AlarmPlan.nextRing(alarm(enabled = false), null, at("2026-12-05T12:00:00"), paris))
    }

    @Test fun dstGapMovesForwardAndLocalTimeIsKept() {
        // 02:30 doesn't exist on 2026-03-29: 03:30 that night
        val gap = alarm(time = "02:30", days = listOf(7), armed = at("2026-03-28T12:00:00"))
        assertEquals(at("2026-03-29T03:30:00"), AlarmPlan.nextRing(gap, null, at("2026-03-28T12:00:00"), paris))
        // 7:00 the day after the change is still 7:00 local
        val daily = alarm(days = (1..7).toList(), armed = at("2026-03-28T12:00:00"))
        assertEquals(at("2026-03-30T07:00:00"), AlarmPlan.nextRing(daily, at("2026-03-29T07:00:00"), at("2026-03-29T08:00:00"), paris))
        assertEquals(at("2026-10-26T07:00:00"), AlarmPlan.nextRing(daily, at("2026-10-25T07:00:00"), at("2026-10-25T08:00:00"), paris))
        // On the fall-back night 01:30 happens twice: the first one
        val night = alarm(time = "02:30", days = listOf(7), armed = at("2026-10-24T12:00:00"))
        val first = LocalDateTime.parse("2026-10-25T02:30:00").atZone(paris).withEarlierOffsetAtOverlap().toInstant().toEpochMilli()
        assertEquals(first, AlarmPlan.nextRing(night, null, at("2026-10-24T12:00:00"), paris))
    }

    @Test fun planPicksTheSoonestAndTheSnooze() {
        val a = alarm(id = "a", time = "07:00", days = (1..7).toList())
        val b = alarm(id = "b", time = "06:30", days = listOf(1))
        val now = at("2026-12-05T12:00:00")
        val n = AlarmPlan.plan(listOf(a, b), AlarmState(), now, paris)!!
        assertEquals("a", n.id)
        assertEquals(at("2026-12-06T07:00:00"), n.at)
        // A snooze due sooner wins
        val s = Snooze("b", at("2026-12-05T11:50:00"), at("2026-12-05T12:05:00"), 60_000)
        val sn = AlarmPlan.plan(listOf(a, b), AlarmState(snooze = s), now, paris)!!
        assertTrue(sn.snooze)
        assertEquals("b", sn.id)
        // The alarm turned off: its snooze goes
        assertNull(AlarmPlan.keepSnooze(listOf(a, b.copy(enabled = false)), s))
        assertNull(AlarmPlan.plan(emptyList(), AlarmState(), now, paris))
    }

    @Test fun oneSnoozeOnly() {
        val r = Ringing("a", 1000, since = 0, before = 0, snoozed = false, code = "ABCDEFGHJKMN")
        val s = AlarmPlan.snooze(r, 120_000)!!
        assertEquals(120_000 + AlarmPlan.SNOOZE_MS, s.until)
        assertEquals(120_000, s.ringMs)
        val again = AlarmPlan.ringAgain(s, s.until, "NMKJHGFEDCBA")
        assertTrue(again.snoozed)
        assertFalse(AlarmPlan.canSnooze(again))
        assertNull(AlarmPlan.snooze(again, s.until + 1000))
    }

    @Test fun stopShowsAfterTenMinutesOfRingingAcrossTheSnooze() {
        val r = Ringing("a", 0, since = 1_000_000, before = 0, snoozed = false, code = "X")
        assertFalse(AlarmPlan.stopAllowed(r, 1_000_000 + 9 * 60_000))
        assertTrue(AlarmPlan.stopAllowed(r, 1_000_000 + 10 * 60_000))
        // 4 minutes before the snooze, 6 after: 10 in all
        val after = Ringing("a", 0, since = 5_000_000, before = 4 * 60_000, snoozed = true, code = "X")
        assertFalse(AlarmPlan.stopAllowed(after, 5_000_000 + 5 * 60_000))
        assertTrue(AlarmPlan.stopAllowed(after, 5_000_000 + 6 * 60_000))
    }

    @Test fun theCodeHasNoLookalikesAndIgnoresCase() {
        val code = AlarmPlan.newCode(Random(7))
        assertEquals(12, code.length)
        assertTrue(code.all { it in AlarmPlan.CODE_LETTERS })
        assertFalse(AlarmPlan.CODE_LETTERS.any { it in "ILOQ01" })
        assertNotEquals(code, AlarmPlan.newCode(Random(8)))
        assertTrue(AlarmPlan.codeMatches(AlarmPlan.codeShown(code).lowercase(), code))
        assertTrue(AlarmPlan.codeMatches(code.chunked(4).joinToString("-"), code))
        assertFalse(AlarmPlan.codeMatches(code.dropLast(1), code))
        assertFalse(AlarmPlan.codeMatches("", ""))
        assertEquals("ABCD EFGH JKMN", AlarmPlan.codeShown("ABCDEFGHJKMN"))
    }

    @Test fun tagsMatchWhateverTheWriting() {
        assertTrue(AlarmPlan.sameTag("04:a2:3b", "04A23B"))
        assertFalse(AlarmPlan.sameTag("04:A2:3B", "04:A2:3C"))
        assertFalse(AlarmPlan.sameTag("", ""))
    }

    @Test fun sunriseFadesFromDimWarmToBrightWhite() {
        assertEquals(1 to 0, AlarmPlan.sunriseLook(0, 0, 900_000))
        assertEquals(25 to 50, AlarmPlan.sunriseLook(450_000, 0, 900_000))
        assertEquals(100 to 100, AlarmPlan.sunriseLook(900_000, 0, 900_000))
        assertEquals(100 to 100, AlarmPlan.sunriseLook(999_999, 0, 900_000))
        val a = alarm().copy(sunrise = true, sunriseMin = 15)
        val n = AlarmPlan.plan(listOf(a), AlarmState(), at("2026-12-05T12:00:00"), paris)!!
        assertEquals(at("2026-12-06T06:45:00"), AlarmPlan.sunriseStart(a, n))
        assertNull(AlarmPlan.sunriseStart(a, n.copy(snooze = true)))
    }

    @Test fun volumeRisesFromItsStartToItsEnd() {
        val a = alarm().copy(volStart = 20, volEnd = 80, rampSec = 120)
        assertEquals(AlarmPlan.loudness(0.2f), AlarmPlan.rampVolume(0, a), 0.0001f)
        assertEquals(AlarmPlan.loudness(0.5f), AlarmPlan.rampVolume(60_000, a), 0.0001f)
        assertEquals(AlarmPlan.loudness(0.8f), AlarmPlan.rampVolume(120_000, a), 0.0001f)
        assertEquals(AlarmPlan.loudness(0.8f), AlarmPlan.rampVolume(999_000, a), 0.0001f)
        assertTrue(AlarmPlan.rising(119_000, a))
        assertFalse(AlarmPlan.rising(120_000, a))
        // No rise: the end volume at once
        assertEquals(AlarmPlan.loudness(0.8f), AlarmPlan.rampVolume(0, a.copy(rampSec = 0)), 0.0001f)
    }

    @Test fun loudnessIsEvenToTheEar() {
        assertEquals(0f, AlarmPlan.loudness(0f), 0f)
        assertEquals(1f, AlarmPlan.loudness(1f), 0.0001f)
        assertEquals(0.1f, AlarmPlan.loudness(0.5f), 0.0001f)
        assertEquals(0.01f, AlarmPlan.loudness(0.0001f), 0.001f)
    }

    @Test fun jsonRoundTrips() {
        val list = AlarmPlan.parse(
            """[{"id":"a","name":"Work","time":"06:45","days":[5,1,1,9],"enabled":true,"armed":5,"tagUid":"04:A2","tagName":"Kitchen",
               "sound":"content://x","soundName":"Bells","vibrate":false,"sunrise":true,"sunriseMin":20,
               "volStart":90,"volEnd":60,"rampSec":5000},{"name":"no id"}]""",
        )
        assertEquals(1, list.size)
        val a = list[0]
        assertEquals(listOf(1, 5), a.days)
        assertEquals("06:45", a.time)
        assertFalse(a.vibrate)
        assertEquals(20, a.sunriseMin)
        // The start never above the end, the rise at most 10 minutes; missing: 5 % to 100 % over a minute
        assertEquals(60, a.volStart)
        assertEquals(60, a.volEnd)
        assertEquals(600, a.rampSec)
        val d = AlarmPlan.parse("""[{"id":"b"}]""")[0]
        assertEquals(listOf(5, 100, 60), listOf(d.volStart, d.volEnd, d.rampSec))
        val st = AlarmState(
            mapOf("a" to 10L), Snooze("a", 10, 20, 30), Ringing("a", 10, 40, 50, true, "ABCDEFGHJKMN"),
        )
        assertEquals(st, AlarmPlan.parseState(AlarmPlan.stateToJson(st)))
        assertEquals(AlarmState(), AlarmPlan.parseState("not json"))
        assertTrue(AlarmPlan.parse("nope").isEmpty())
    }

    @Test fun beginRingsOnceAndCountsTheTime() {
        val next = casa.mignon.beacon.alarms.Next("a", 1000, 1000, snooze = false)
        val (st, r) = AlarmPlan.begin(AlarmState(), next, alarmExists = true, now = 1005, code = "ABCDEFGHJKMN")
        assertEquals(Ringing("a", 1000, 1005, 0, false, "ABCDEFGHJKMN"), r)
        assertEquals(1000L, st.rang["a"])
        assertEquals(r, st.ringing)
        // The same time again (the receiver and the ringing screen both asked): unchanged
        val (again, r2) = AlarmPlan.begin(st, next, true, 9999, "NMKJHGFEDCBA")
        assertEquals(st, again)
        assertEquals(r, r2)
    }

    @Test fun beginWhileAnotherRingsOrForAGoneAlarmOnlyCountsIt() {
        val ringing = Ringing("b", 500, 600, 0, false, "X")
        val (st, r) = AlarmPlan.begin(AlarmState(ringing = ringing), casa.mignon.beacon.alarms.Next("a", 1000, 1000, false), true, 1005, "Y")
        assertNull(r)
        assertEquals(ringing, st.ringing)
        assertEquals(1000L, st.rang["a"])
        val (gone, r2) = AlarmPlan.begin(AlarmState(), casa.mignon.beacon.alarms.Next("a", 1000, 1000, false), false, 1005, "Y")
        assertNull(r2)
        assertNull(gone.ringing)
        assertEquals(1000L, gone.rang["a"])
    }

    @Test fun beginAfterTheSnoozeUsesIt() {
        val sn = Snooze("a", 1000, 2000, 90_000)
        val (st, r) = AlarmPlan.begin(AlarmState(snooze = sn), casa.mignon.beacon.alarms.Next("a", 2000, 1000, snooze = true), true, 2001, "Z")
        assertTrue(r!!.snoozed)
        assertEquals(90_000L, r.before)
        assertEquals(1000L, r.slot)
        assertNull(st.snooze)
    }

    @Test fun clockIsTwentyFourHours() {
        assertEquals("22:23", AlarmPlan.clock(at("2026-12-05T22:23:40"), paris))
        assertEquals("07:05", AlarmPlan.clock(at("2026-12-06T07:05:00"), paris))
    }

    @Test fun staleRingingIsClearedOnlyWhenGoneOrPastTheHour() {
        val r = Ringing("a", 0, since = 1_000_000, before = 5 * 60_000, snoozed = true, code = "X")
        assertEquals(false, AlarmPlan.stale(r, true, 1_000_000 + 30 * 60_000))
        assertEquals(true, AlarmPlan.stale(r, true, 1_000_000 + 55 * 60_000))
        assertEquals(true, AlarmPlan.stale(r, false, 1_000_000))
    }
}
