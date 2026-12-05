package casa.mignon.beacon

import casa.mignon.beacon.automation.Automations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutomationsTest {
    // What web/src/lib/store.ts writes under "beacon.automations"
    private val json = """
        [
          {"id":"a1b2c3","key":"00112233445566778899aabb","name":"Bedtime","actions":[
            {"type":"dnd","mode":"on"},
            {"type":"volume","stream":"media","level":20},
            {"type":"flashlight","mode":"toggle"},
            {"type":"teleport"},
            {"type":"shield","mode":"on"}
          ]},
          {"id":"","key":"x","name":"broken"},
          "not an object",
          {"id":"ffee","key":"aabbccddeeff","name":"Car","actions":[{"type":"open_app","package":"com.spotify.music","label":"Spotify"}]}
        ]
    """

    @Test
    fun readsWhatTheWebSideStores() {
        val list = Automations.parse(json)
        assertEquals(listOf("Bedtime", "Car"), list.map { it.name })
        val bed = list[0]
        assertEquals(listOf("dnd", "volume", "flashlight", "shield"), bed.actions.map { it.type })
        assertEquals("20", bed.actions[1].str("level"))
        assertEquals("Spotify", list[1].actions[0].str("label"))
    }

    @Test
    fun aTagNeedsTheRightKey() {
        val list = Automations.parse(json)
        assertEquals("Bedtime", Automations.find(list, "a1b2c3", "00112233445566778899aabb")?.name)
        assertNull(Automations.find(list, "a1b2c3", "00112233445566778899aabc"))
        assertNull(Automations.find(list, "nope", "00112233445566778899aabb"))
    }

    @Test
    fun brokenStorageMeansNoAutomations() {
        assertEquals(emptyList<Any>(), Automations.parse(null))
        assertEquals(emptyList<Any>(), Automations.parse("{oops"))
    }

    @Test
    fun tryItNowActions() {
        assertEquals(listOf("wifi", "ringer"), Automations.parseActions("""[{"type":"wifi"},{"type":"ringer","mode":"silent"},{"x":1}]""").map { it.type })
    }

    @Test
    fun volumeSteps() {
        assertEquals(0, Automations.volumeStep(0, 15))
        assertEquals(8, Automations.volumeStep(50, 15))
        assertEquals(15, Automations.volumeStep(140, 15))
    }
}
