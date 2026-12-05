package casa.mignon.beacon

import casa.mignon.beacon.automation.IntentSpec
import casa.mignon.beacon.automation.Steps
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class IntentSpecTest {
    private fun step(json: String) = Steps.parseList(JSONArray("[$json]"))[0]

    @Test fun buildsTypedExtrasAndComponent() {
        val s = step("""{"id":"1","type":"intent","target":"broadcast","action":"com.x.GO","data":"geo:0,0?q={place}","component":"com.x/.Recv",
            "categories":["android.intent.category.DEFAULT"," "],"extras":[{"key":"n","type":"int","value":"42"},{"key":"on","type":"bool","value":"yes"},{"key":"t","type":"string","value":"{place}"},{"key":"","type":"string","value":"x"}]}""")
        val spec = IntentSpec.from(s) { it.replace("{place}", "Paris") }
        assertEquals("broadcast", spec.target)
        assertEquals("geo:0,0?q=Paris", spec.data)
        assertEquals("com.x" to "com.x.Recv", spec.component)
        assertEquals(listOf("android.intent.category.DEFAULT"), spec.categories)
        assertEquals(listOf(42, true, "Paris"), spec.extras.map { it.value })
    }

    @Test fun refusesWhatCantWork() {
        assertThrows(IllegalArgumentException::class.java) { IntentSpec.from(step("""{"id":"1","type":"intent"}""")) { it } }
        assertThrows(IllegalArgumentException::class.java) { IntentSpec.from(step("""{"id":"1","type":"intent","action":"x","extras":[{"key":"n","type":"int","value":"many"}]}""")) { it } }
        assertThrows(IllegalArgumentException::class.java) { IntentSpec.from(step("""{"id":"1","type":"intent","target":"service","action":"x"}""")) { it } }
        assertEquals("com.a" to "com.b.C", IntentSpec.parseComponent("com.a/com.b.C"))
    }
}
