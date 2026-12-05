package casa.mignon.beacon

import casa.mignon.beacon.automation.Conditions
import casa.mignon.beacon.automation.Effects
import casa.mignon.beacon.automation.Engine
import casa.mignon.beacon.automation.Flow
import casa.mignon.beacon.automation.Outcome
import casa.mignon.beacon.automation.Pos
import casa.mignon.beacon.automation.RunContext
import casa.mignon.beacon.automation.Sensors
import casa.mignon.beacon.automation.Step
import casa.mignon.beacon.automation.Steps
import casa.mignon.beacon.automation.Template
import casa.mignon.beacon.automation.Turns
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class EngineTest {
    class FakeSensors(var at: ZonedDateTime = ZonedDateTime.of(2026, 12, 7, 23, 15, 0, 0, ZoneId.of("Europe/Paris"))) : Sensors {
        var ssid: String? = "\"Home\""
        var batt = 40
        var plugged = false
        var phones = true
        var dnd = false
        override fun now() = at
        override fun wifiSsid() = ssid
        override fun battery() = batt
        override fun charging() = plugged
        override fun headphones() = phones
        override fun dndOn() = dnd
    }

    /** Records what ran (with its text filled); "fail" steps fail. */
    class FakeEffects : Effects {
        val done = mutableListOf<String>()
        var slept = 0L
        override fun perform(step: Step, ctx: RunContext): Outcome {
            if (step.type == "fail") return Outcome.fail("nope")
            if (step.type == "boom") throw IllegalStateException("Exploded")
            done += step.type + (step.str("text").takeIf { it.isNotEmpty() }?.let { ":" + ctx.text(it) } ?: "")
            return Outcome.OK
        }
        override fun sleep(ms: Long) { slept += ms }
    }

    private fun steps(json: String): List<Step> = Steps.parseList(JSONArray(json))
    private val sensors = FakeSensors()
    private fun engine(fx: FakeEffects, vars: MutableMap<String, String> = mutableMapOf(), onError: String = "continue") =
        Engine(fx, RunContext(sensors, vars), onError)

    @Test fun runsInOrderAndWaitsInline() {
        val fx = FakeEffects()
        val e = engine(fx)
        val f = e.run(steps("""[{"id":"1","type":"toast","text":"a"},{"id":"2","type":"wait","seconds":5},{"id":"3","type":"vibrate"}]"""))
        assertEquals(Flow.Next, f)
        assertEquals(listOf("toast:a", "vibrate"), fx.done)
        assertEquals(5000L, fx.slept)
        assertEquals(listOf("ok", "ok", "ok"), e.results.map { it.result })
    }

    @Test fun removedStepsAreSkippedNotFailed() {
        // Printing was removed in 0.2.1: a stored print step is passed over, even when errors stop the run
        val fx = FakeEffects()
        val e = engine(fx, onError = "stop")
        val f = e.run(steps("""[{"id":"1","type":"print_page","title":"x"},{"id":"2","type":"vibrate"}]"""))
        assertEquals(Flow.Next, f)
        assertEquals(listOf("vibrate"), fx.done)
        assertEquals("skipped", e.results[0].result)
        assertEquals(Steps.GONE_NOTE, e.results[0].note)
    }

    @Test fun stopOnErrorOrGoOn() {
        val list = steps("""[{"id":"1","type":"fail"},{"id":"2","type":"vibrate"}]""")
        val a = FakeEffects()
        assertEquals(Flow.Stop, engine(a, onError = "stop").run(list))
        assertEquals(emptyList<String>(), a.done)
        val b = FakeEffects()
        val e = engine(b)
        e.run(list)
        assertEquals(listOf("vibrate"), b.done)
        assertEquals("nope", e.results[0].note)
        // A step's own choice wins over the automation's
        val c = FakeEffects()
        engine(c, onError = "stop").run(steps("""[{"id":"1","type":"boom","onError":"continue"},{"id":"2","type":"vibrate"}]"""))
        assertEquals(listOf("vibrate"), c.done)
    }

    @Test fun ifElseRepeatAndStop() {
        val fx = FakeEffects()
        val list = steps("""[
            {"id":"1","type":"if","conds":[{"type":"time","from":"22:00","to":"07:00"}],"then":[{"id":"2","type":"toast","text":"night"}],"else":[{"id":"3","type":"toast","text":"day"}]},
            {"id":"4","type":"repeat","times":3,"steps":[{"id":"5","type":"vibrate"}]},
            {"id":"6","type":"stop"},
            {"id":"7","type":"toast","text":"never"}
        ]""")
        assertEquals(Flow.Stop, engine(fx).run(list))
        assertEquals(listOf("toast:night", "vibrate", "vibrate", "vibrate"), fx.done)
    }

    @Test fun stepConditionsSkip() {
        val fx = FakeEffects()
        val e = engine(fx)
        e.run(steps("""[{"id":"1","type":"toast","text":"x","when":[{"type":"charging","is":true}]},{"id":"2","type":"toast","text":"y","when":[{"type":"charging"},{"type":"headphones"}],"whenAny":true}]"""))
        assertEquals(listOf("toast:y"), fx.done)
        assertEquals("skipped", e.results[0].result)
    }

    @Test fun variablesAndTemplates() {
        val vars = mutableMapOf("count" to "2")
        val fx = FakeEffects()
        val e = engine(fx, vars)
        e.run(steps("""[
            {"id":"1","type":"set_var","name":"count","op":"add","value":"3"},
            {"id":"2","type":"set_var","name":"mode","op":"toggle"},
            {"id":"3","type":"set_var","name":"who","op":"set","value":"Beedy {count}"},
            {"id":"4","type":"toast","text":"{who} at {time}, {battery}%, {nope}, {\"on\": true}"},
            {"id":"5","type":"if","conds":[{"type":"var","name":"count","op":">","value":"4"}],"then":[{"id":"6","type":"toast","text":"big"}]}
        ]"""))
        assertEquals("5", vars["count"])
        assertEquals("yes", vars["mode"])
        assertEquals(listOf("toast:Beedy 5 at 23:15, 40%, {nope}, {\"on\": true}", "toast:big"), fx.done)
    }

    @Test fun httpJsonPath() {
        val ctx = RunContext(sensors, mutableMapOf(), mutableMapOf("http.body" to """{"main":{"temp":21.0,"list":[{"n":"a"},{"n":"b"}]},"ok":true}"""))
        assertEquals("21", ctx.text("{http.json.main.temp}"))
        assertEquals("b", ctx.text("{http.json.main.list.1.n}"))
        assertEquals("true", Template.jsonPath("""{"ok":true}""", "ok"))
        assertEquals("{http.json.missing}", ctx.text("{http.json.missing}"))
    }

    @Test fun longWaitSuspendsAndResumes() {
        val list = steps("""[
            {"id":"1","type":"toast","text":"a"},
            {"id":"2","type":"repeat","times":2,"steps":[{"id":"3","type":"wait","seconds":60},{"id":"4","type":"toast","text":"b"}]},
            {"id":"5","type":"toast","text":"c"}
        ]""")
        val fx = FakeEffects()
        val f = engine(fx).run(list)
        assertTrue(f is Flow.Suspend)
        f as Flow.Suspend
        assertEquals(60_000L, f.ms)
        assertEquals(listOf(Pos(1, "steps", 0), Pos(0)), f.path)
        // The path survives JSON (the alarm carries it)
        val path = Pos.listFromJson(Pos.listToJson(f.path))
        val fx2 = FakeEffects()
        val f2 = engine(fx2).run(list, path)
        assertTrue(f2 is Flow.Suspend)
        assertEquals(listOf(Pos(1, "steps", 1), Pos(0)), (f2 as Flow.Suspend).path)
        assertEquals(listOf("toast:b"), fx2.done)
        val fx3 = FakeEffects()
        assertEquals(Flow.Next, engine(fx3).run(list, f2.path))
        assertEquals(listOf("toast:b", "toast:c"), fx3.done)
    }

    @Test fun suspendInsideIfResumesInTheSameBranch() {
        val list = steps("""[{"id":"1","type":"if","conds":[{"type":"charging","is":false}],"then":[{"id":"2","type":"wait","seconds":120},{"id":"3","type":"toast","text":"then"}],"else":[{"id":"4","type":"toast","text":"else"}]}]""")
        val f = engine(FakeEffects()).run(list) as Flow.Suspend
        sensors.plugged = true // conditions aren't asked again on resume
        val fx = FakeEffects()
        engine(fx).run(list, f.path)
        assertEquals(listOf("toast:then"), fx.done)
        sensors.plugged = false
    }

    @Test fun conditions() {
        assertTrue(Conditions.inRange(LocalTime.of(23, 0), LocalTime.of(22, 0), LocalTime.of(7, 0)))
        assertTrue(Conditions.inRange(LocalTime.of(6, 59), LocalTime.of(22, 0), LocalTime.of(7, 0)))
        assertFalse(Conditions.inRange(LocalTime.of(7, 0), LocalTime.of(22, 0), LocalTime.of(7, 0)))
        assertTrue(Conditions.inRange(LocalTime.of(9, 0), LocalTime.of(8, 0), LocalTime.of(18, 0)))
        val s = FakeSensors()
        val c = Steps.parseConds(JSONArray("""[
            {"type":"days","days":[1]},{"type":"wifi","ssid":"home"},{"type":"wifi","ssid":"Work","is":false},
            {"type":"battery","op":"below","level":50},{"type":"headphones"},{"type":"dnd","is":false}
        ]"""))
        // 2026-12-07 is a Monday
        c.forEach { assertTrue(it.type, Conditions.holds(it, s) { null }) }
        s.ssid = null
        assertFalse(Conditions.holds(c[1], s) { null })
        assertTrue(Conditions.compare("10", ">", "9"))
        assertTrue(Conditions.compare("Hello", "contains", "ell"))
        assertTrue(Conditions.compare("yes", "=", "YES"))
    }

    @Test fun turnsTakeTurns() {
        assertEquals(listOf(0, 1, 2, 0), (0..3).map { Turns.index(it, 3) })
        assertEquals(0, Turns.index(5, 1))
    }
}
