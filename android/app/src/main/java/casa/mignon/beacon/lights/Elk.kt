package casa.mignon.beacon.lights

import kotlin.random.Random

/**
 * Frames for "Lotus Lantern" LED controllers (ELK-BLEDOM and friends), the same as Lights'
 * web/src/lib/protocol.ts (lights/docs/ble-protocol.md): 9 bytes 7E <len> <cmd> … EF. Controllers
 * whose name contains "ELK-*" want commands 01, 03, 04 wrapped in a 21-byte obfuscation. Pure: the
 * Bluetooth side is BleLight.kt.
 */
object Elk {
    const val SERVICE = "0000fff0-0000-1000-8000-00805f9b34fb"
    const val CHARACTERISTIC = "0000fff3-0000-1000-8000-00805f9b34fb"
    val NAME_PREFIXES = listOf("ELK-", "ELK~", "LED LIGHT STRIP", "XSL-", "MELK", "BLEDOM", "ELK-BLE")

    private fun frame(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }
    private fun clamp(n: Int, lo: Int, hi: Int) = n.coerceIn(lo, hi)

    fun power(on: Boolean) = frame(0x7e, 0x04, 0x04, if (on) 1 else 0, 0x00, if (on) 1 else 0, 0xff, 0x00, 0xef)

    fun color(hex: String): ByteArray {
        val (r, g, b) = rgb(hex)
        return frame(0x7e, 0x07, 0x05, 0x03, r, g, b, 0x10, 0xef)
    }

    fun brightness(pct: Int) = frame(0x7e, 0x04, 0x01, clamp(pct, 0, 100), 0x01, 0xff, 0xff, 0x00, 0xef)

    fun effect(n: Int) = frame(0x7e, 0x05, 0x03, 0x80 + clamp(n, 0, 28), 0x03, 0xff, 0xff, 0x00, 0xef)

    fun speed(pct: Int) = frame(0x7e, 0x04, 0x02, clamp(pct, 0, 100), 0xff, 0xff, 0xff, 0x00, 0xef)

    fun rgb(hex: String): Triple<Int, Int, Int> {
        val n = hex.removePrefix("#").toIntOrNull(16) ?: 0
        return Triple((n shr 16) and 255, (n shr 8) and 255, n and 255)
    }

    /** White 0 (warm) – 100 (cool) as the RGB mix an RGB strip can show (Lights' whiteHex). */
    fun whiteHex(white: Int): String {
        val t = clamp(white, 0, 100) / 100.0
        val warm = doubleArrayOf(255.0, 150.0, 60.0); val w = doubleArrayOf(255.0, 255.0, 255.0); val cold = doubleArrayOf(190.0, 215.0, 255.0)
        fun mix(a: DoubleArray, b: DoubleArray, k: Double) = DoubleArray(3) { a[it] + (b[it] - a[it]) * k }
        val c = if (t < 0.5) mix(warm, w, t * 2) else mix(w, cold, (t - 0.5) * 2)
        return "#" + c.joinToString("") { Math.round(it).toInt().coerceIn(0, 255).toString(16).padStart(2, '0') }
    }

    /**
     * What a lights step sends, in order: power first (every step that shows something turns the strip
     * on, even when it was off), then the look, then the brightness (Lights' framesFor).
     */
    fun framesFor(mode: String, color: String, level: Int, white: Int, effect: Int, speed: Int): List<ByteArray> = when (mode) {
        "off" -> listOf(power(false))
        "on" -> listOf(power(true))
        "color" -> listOf(power(true), color(color), brightness(level))
        "white" -> listOf(power(true), color(whiteHex(white)), brightness(level))
        "brightness" -> listOf(power(true), brightness(level))
        "effect" -> listOf(power(true), effect(effect), speed(speed), brightness(level))
        else -> listOf(power(true))
    }

    /**
     * The pause after a frame, before the next one in the same connection. A strip that was off takes
     * a moment to wake after "power on" and drops what comes right behind it (seen on an ELK-BLEDOM:
     * a color step alone did nothing while off), so the look waits for it.
     */
    fun pauseAfter(frame: ByteArray, noResponse: Boolean): Long =
        if (frame.contentEquals(power(true))) POWER_ON_PAUSE_MS else if (noResponse) 60 else 0

    const val POWER_ON_PAUSE_MS = 400L

    private val KEY = intArrayOf(42, 127, 193, 148, 51, 222, 69, 224, 139, 17, 92, 166, 9, 242, 125, 184)

    fun needsWrap(cmd: ByteArray) = cmd[2].toInt() == 0x01 || cmd[2].toInt() == 0x03 || cmd[2].toInt() == 0x04
    fun isEncryptedName(name: String?) = name?.contains("ELK-*") == true

    fun wrap(cmd: ByteArray, random: ByteArray = Random.nextBytes(12)): ByteArray {
        val plain = cmd.copyOf()
        plain[0] = 0xaa.toByte(); plain[8] = 0x55
        val r = IntArray(12) { random[it].toInt() and 255 }
        val out = ByteArray(21)
        for (i in 0 until 9) {
            val ks = ((r[i] * 27) and 255) xor ((r[(i + 3) % 12] + 55) and 255) xor ((r[(i + 7) % 12] shr 2) and 255) xor ((i * 85) and 255)
            out[i] = ((plain[i].toInt() and 255) xor ks).toByte()
        }
        for (i in 0 until 12) out[9 + i] = (r[i] xor KEY[i % 16]).toByte()
        return out
    }

    fun unwrap(data: ByteArray): ByteArray {
        val r = IntArray(12) { (data[9 + it].toInt() and 255) xor KEY[it % 16] }
        return ByteArray(9) { i ->
            val ks = ((r[i] * 27) and 255) xor ((r[(i + 3) % 12] + 55) and 255) xor ((r[(i + 7) % 12] shr 2) and 255) xor ((i * 85) and 255)
            ((data[i].toInt() and 255) xor ks).toByte()
        }
    }

    fun forDevice(cmd: ByteArray, encrypted: Boolean) = if (encrypted && needsWrap(cmd)) wrap(cmd) else cmd

    fun hex(b: ByteArray) = b.joinToString(" ") { (it.toInt() and 255).toString(16).padStart(2, '0') }
}
