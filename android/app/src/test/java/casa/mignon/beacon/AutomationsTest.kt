package casa.mignon.beacon

import casa.mignon.beacon.automation.Steps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AutomationsTest {
    // What web/src/lib/store.ts writes under "beacon.automations" (0.2: turns of steps)
    private val json = """
        [
          {"id":"a1b2c3","key":"00112233445566778899aabb","name":"Desk","icon":"desk","v":2,"confirm":"popup","onError":"stop","turns":[
            [{"id":"s1","type":"dnd","mode":"on"},{"id":"s2","type":"if","conds":[{"type":"time","from":"22:00","to":"07:00"}],"then":[{"id":"s3","type":"toast","text":"hi"}],"else":[]}],
            [{"id":"s4","type":"dnd","mode":"off"}]
          ]},
          {"id":"old","key":"k1","name":"Bedtime","actions":[
            {"type":"dnd","mode":"on"},{"type":"volume","stream":"media","level":"20"},{"type":"wifi"},{"type":"intent","uri":"spotify:x","package":"com.spotify.music"},{"type":"teleport"}
          ]},
          {"id":"","key":"x","name":"broken"},
          "not an object"
        ]
    """.trimIndent()

    @Test fun parsesTurnsAndNestedSteps() {
        val all = Steps.parseAll(json)
        assertEquals(2, all.size)
        val a = all[0]
        assertEquals(2, a.turns.size)
        assertEquals("popup", a.confirm)
        assertEquals("stop", a.onError)
        val iff = a.turns[0][1]
        assertEquals("if", iff.type)
        assertEquals("22:00", iff.conds[0].from)
        assertEquals("hi", iff.list("then")[0].str("text"))
    }

    @Test fun migratesOldActions() {
        val b = Steps.parseAll(json)[1]
        assertEquals(listOf("dnd", "volume", "panel", "open_url"), b.turns[0].map { it.type })
        assertEquals(20, b.turns[0][1].int("level"))
        assertEquals("wifi", b.turns[0][2].str("panel"))
        assertEquals("com.spotify.music", b.turns[0][3].str("package"))
        assertEquals("continue", b.onError)
    }

    @Test fun keyMustMatch() {
        val all = Steps.parseAll(json)
        assertNotNull(Steps.find(all, "a1b2c3", "00112233445566778899aabb"))
        assertNull(Steps.find(all, "a1b2c3", "00112233445566778899aabc"))
        assertNull(Steps.find(all, "nope", "x"))
    }

    @Test fun badJsonIsEmpty() {
        assertEquals(0, Steps.parseAll("{").size)
        assertEquals(0, Steps.parseAll(null).size)
    }

    @Test fun volumeSteps() {
        assertEquals(0, Steps.volumeStep(0, 15))
        assertEquals(8, Steps.volumeStep(50, 15))
        assertEquals(15, Steps.volumeStep(150, 15))
    }
}
