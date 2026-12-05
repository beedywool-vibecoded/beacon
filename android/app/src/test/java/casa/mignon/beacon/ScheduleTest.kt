package casa.mignon.beacon

import casa.mignon.beacon.chores.Chore
import casa.mignon.beacon.chores.Schedule
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

// The same cases as web/src/lib/chores.test.ts: both sides agree on when a chore is due.
class ScheduleTest {
    private val paris = ZoneId.of("Europe/Paris")
    private fun at(s: String) = LocalDateTime.parse(s).atZone(paris).toInstant().toEpochMilli()
    private fun chore(kind: String, every: Int = 1, unit: String = "days", days: List<Int> = emptyList(), time: String = "20:00", created: Long = 0) =
        Chore("c", "k", "Plants", "plant", kind, every, unit, days, time, created)

    @Test fun everyHoursIsRealHoursAcrossDst() {
        assertEquals(at("2026-03-29T05:00:00"), Schedule.dueAt(chore("every", 6, "hours"), at("2026-03-28T22:00:00"), paris))
    }

    @Test fun everyDaysKeepsLocalTime() {
        val c = chore("every", 2)
        assertEquals(at("2026-03-30T20:00:00"), Schedule.dueAt(c, at("2026-03-28T20:00:00"), paris))
        assertEquals(at("2026-10-26T20:00:00"), Schedule.dueAt(c, at("2026-10-24T20:00:00"), paris))
    }

    @Test fun neverDoneCountsFromCreation() {
        assertEquals(at("2026-12-02T10:00:00"), Schedule.dueAt(chore("every", created = at("2026-12-01T10:00:00")), null, paris))
    }

    @Test fun fixedDays() {
        val c = chore("weekly", days = listOf(2), created = at("2026-12-01T00:00:00"))
        assertEquals(at("2026-12-01T20:00:00"), Schedule.dueAt(c, null, paris))
        assertEquals(at("2026-12-08T20:00:00"), Schedule.dueAt(c, at("2026-12-01T21:00:00"), paris))
        assertEquals(at("2026-12-08T20:00:00"), Schedule.dueAt(c, at("2026-12-01T15:00:00"), paris))
        assertEquals(at("2026-12-01T20:00:00"), Schedule.dueAt(c, at("2026-12-01T06:00:00"), paris))
        assertEquals(at("2026-03-29T03:30:00"), Schedule.nextSlot(at("2026-03-28T12:00:00"), listOf(7), "02:30", paris))
    }

    /** After a reboot the receiver plans again from the stored data: due ones now, one alarm for the next. */
    @Test fun rebootPlan() {
        val a = chore("every", 1).copy(id = "a")
        val b = chore("every", 3).copy(id = "b")
        val c = chore("weekly", days = emptyList()).copy(id = "c")
        val done = mapOf("a" to listOf(at("2026-12-01T08:00:00")), "b" to listOf(at("2026-12-01T09:00:00")))
        val (due, next) = Schedule.plan(listOf(a, b, c), done, at("2026-12-02T12:00:00"), paris)
        assertEquals(listOf("a"), due.map { it.id })
        assertEquals(at("2026-12-04T09:00:00"), next)
        val (none, later) = Schedule.plan(emptyList(), emptyMap(), 0, paris)
        assertEquals(0, none.size)
        assertEquals(null, later)
    }

    @Test fun parseAndKeepThirty() {
        val list = Schedule.parse("""[{"id":"x","key":"k","name":"Bins","icon":"trash","schedule":{"kind":"weekly","days":[2,4],"time":"19:30"},"created":5}]""")
        assertEquals(listOf(2, 4), list[0].days)
        assertEquals("19:30", list[0].time)
        val done = Schedule.parseDone(Schedule.doneToJson(mapOf("x" to (1L..40L).toList())))
        assertEquals(30, done["x"]!!.size)
        assertEquals(40L, done["x"]!!.last())
    }
}
