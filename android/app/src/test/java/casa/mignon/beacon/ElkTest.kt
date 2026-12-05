package casa.mignon.beacon

import casa.mignon.beacon.lights.Elk
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

// The frames of lights/docs/ble-protocol.md (tested there on a real ELK-BLEDOM).
class ElkTest {
    private fun h(s: String) = s.split(' ').map { it.toInt(16).toByte() }.toByteArray()

    @Test fun frames() {
        assertArrayEquals(h("7e 04 04 01 00 01 ff 00 ef"), Elk.power(true))
        assertArrayEquals(h("7e 04 04 00 00 00 ff 00 ef"), Elk.power(false))
        assertArrayEquals(h("7e 07 05 03 ff 8a 3d 10 ef"), Elk.color("#ff8a3d"))
        assertArrayEquals(h("7e 04 01 14 01 ff ff 00 ef"), Elk.brightness(20))
        assertArrayEquals(h("7e 04 01 64 01 ff ff 00 ef"), Elk.brightness(150))
        assertArrayEquals(h("7e 05 03 88 03 ff ff 00 ef"), Elk.effect(8))
        assertArrayEquals(h("7e 04 02 4b ff ff ff 00 ef"), Elk.speed(75))
    }

    @Test fun whiteMixMatchesLights() {
        assertEquals("#ff963c", Elk.whiteHex(0))
        assertEquals("#ffffff", Elk.whiteHex(50))
        assertEquals("#bed7ff", Elk.whiteHex(100))
    }

    @Test fun stepFrames() {
        assertEquals(listOf("7e 04 04 00 00 00 ff 00 ef"), Elk.framesFor("off", "#000000", 0, 0, 0, 0).map(Elk::hex))
        val warm = Elk.framesFor("white", "", 20, 10, 0, 0).map(Elk::hex)
        assertEquals(3, warm.size)
        assertEquals("7e 04 01 14 01 ff ff 00 ef", warm[2])
        assertEquals(4, Elk.framesFor("effect", "", 100, 0, 21, 60).size)
    }

    @Test fun everyShowingStepPowersOnFirst() {
        val on = Elk.hex(Elk.power(true))
        for (mode in listOf("on", "color", "white", "effect", "brightness")) {
            assertEquals(mode, on, Elk.hex(Elk.framesFor(mode, "#ff0000", 50, 50, 3, 50).first()))
        }
        // The strip wakes before the look: a pause after power on, the usual pacing otherwise
        assertEquals(Elk.POWER_ON_PAUSE_MS, Elk.pauseAfter(Elk.power(true), noResponse = true))
        assertEquals(60L, Elk.pauseAfter(Elk.color("#ff0000"), noResponse = true))
        assertEquals(0L, Elk.pauseAfter(Elk.color("#ff0000"), noResponse = false))
    }

    @Test fun obfuscationRoundTrips() {
        val r = ByteArray(12) { (it * 37 + 5).toByte() }
        val cmd = Elk.power(true)
        val w = Elk.wrap(cmd, r)
        assertEquals(21, w.size)
        val back = Elk.unwrap(w)
        assertArrayEquals(h("aa 04 04 01 00 01 ff 00 55"), back)
        assertArrayEquals(Elk.color("#123456"), Elk.forDevice(Elk.color("#123456"), true)) // 05 isn't wrapped
        assertEquals(21, Elk.forDevice(Elk.brightness(5), true).size)
    }
}
