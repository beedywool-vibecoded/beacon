package casa.mignon.beacon

import casa.mignon.beacon.print.BitStream
import casa.mignon.beacon.print.Fit
import casa.mignon.beacon.print.HbplCodes
import casa.mignon.beacon.print.HbplJob
import casa.mignon.beacon.print.PageGeometry
import casa.mignon.beacon.print.Paper
import casa.mignon.beacon.print.RawPrinter
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.GZIPInputStream
import kotlin.concurrent.thread

/**
 * The Kotlin encoder against the native foo2hbpl1 (press/driver/foo2hbpl1.c, gcc -O2): the
 * fixtures in resources/hbpl are its output for the synthetic pages below, made with
 * `foo2hbpl1 -J test-job -U beedy < page.pgm|ppm` (the pages written by the same generator in
 * Python). The C's date, time and host name lines are read back and given to HbplJob, so the
 * whole job must match byte for byte.
 */
class HbplTest {
    private class Page(val w: Int, val h: Int, val px: (x: Int, y: Int) -> Int)

    /** The fixtures' generator: gradient, text-like strokes, noise, a disc. Must stay as is. */
    private fun synth(w: Int, h: Int, seed: Int): Page {
        val img = IntArray(w * h)
        var st = seed
        for (y in 0 until h) for (x in 0 until w) {
            var r = 255; var g = 255; var b = 255
            if (y < h / 4) {
                val v = x * 255 / (w - 1)
                r = v; g = 255 - v; b = y * 255 / h
            } else if (y < h / 2) {
                if ((x / 3 + y / 5) % 7 < 2 && (x / 20) % 2 == 0) {
                    if ((x / 40) % 3 != 0) { r = 0; g = 0; b = 0 } else { r = 20; g = 40; b = 200 }
                }
            } else if (y < h / 2 + h / 8 && x < w / 2) {
                st = st xor (st shl 13); st = st xor (st ushr 17); st = st xor (st shl 5)
                r = st and 255; g = st ushr 8 and 255; b = st ushr 16 and 255
            } else if (y >= 3 * h / 4) {
                val cx = w / 2; val cy = 7 * h / 8; val rad = h / 10
                if ((x - cx) * (x - cx) + (y - cy) * (y - cy) < rad * rad) { r = 200; g = 30; b = 60 }
            }
            img[y * w + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        return Page(w, h) { x, y -> img[y * w + x] }
    }

    /** A paper-size page, mostly white, computed on the fly (no 17 MB array). */
    private fun blocks(w: Int, h: Int) = Page(w, h) { x, y ->
        val v = when {
            y in 300 until 700 && x in 300 until w - 300 -> 0
            y in 1000 until 1100 && x in 400 until 2400 && (x / 6 + y / 9) % 5 < 2 -> 0
            y in 2000 until 2600 && x in 600 until 1800 -> 128
            y in 3000 until 3010 -> 0
            else -> 255
        }
        (0xFF shl 24) or (v * 0x010101)
    }

    private fun fixture(name: String): ByteArray =
        GZIPInputStream(javaClass.getResourceAsStream("/hbpl/$name.hbpl.gz")!!).use { it.readBytes() }

    /** A job like the fixture's: same date, time and host as the C wrote. */
    private fun jobLike(expected: ByteArray, color: Boolean): HbplJob {
        val head = String(expected, 0, minOf(2000, expected.size), Charsets.ISO_8859_1)
        fun line(key: String) = Regex("$key=([^\"\\n]*)").find(head)!!.groupValues[1]
        val date = LocalDateTime.parse(line("DATE") + " " + line("TIME"), DateTimeFormatter.ofPattern("MM/dd/yyyy HH:mm:ss"))
        return HbplJob(color, "test-job", "beedy", date, host = line("@CNAM"))
    }

    private fun HbplJob.add(p: Page) = addPage(p.w, p.h) { y, out -> for (x in 0 until p.w) out[x] = p.px(x, y) }

    private fun assertSame(expected: ByteArray, actual: ByteArray) {
        val i = (0 until minOf(expected.size, actual.size)).firstOrNull { expected[it] != actual[it] }
        assertTrue("First difference at byte $i (sizes ${expected.size} / ${actual.size})", i == null && expected.size == actual.size)
    }

    private fun check(name: String, color: Boolean, vararg pages: Page) {
        val expected = fixture(name)
        val job = jobLike(expected, color)
        for (p in pages) job.add(p)
        val bytes = job.finish()
        System.getenv("HBPL_DUMP")?.let { File(it, "$name.kt.hbpl").writeBytes(bytes) }
        assertSame(expected, bytes)
    }

    @Test fun grayPageMatchesTheC() = check("g300", false, synth(300, 200, 1))
    @Test fun colourPageMatchesTheC() = check("c300", true, synth(300, 200, 2))
    @Test fun grayOddWidthMatchesTheC() = check("g517", false, synth(517, 333, 3))
    @Test fun colourOddWidthMatchesTheC() = check("c517", true, synth(517, 333, 4))
    @Test fun grayA5SheetMatchesTheC() = check("a5", false, blocks(3496, 4961))
    @Test fun twoPagesMatchTheC() = check("two", false, synth(300, 200, 1), synth(517, 333, 3))

    @Test
    fun repeatedPageEqualsEncodingItAgain() {
        val expected = fixture("rep") // the C fed the same page twice
        val job = jobLike(expected, true)
        val first = job.add(synth(300, 200, 2))
        job.repeatPage(first)
        assertEquals(2, job.pages)
        assertSame(expected, job.finish())
    }

    private fun bits(write: (BitStream) -> Unit): String {
        val s = BitStream(16)
        write(s)
        return (0 until s.off).joinToString("") { Integer.toBinaryString((s.buf[it].toInt() and 0xFF) or 0x100).substring(1) }
    }

    private fun padded(code: String) = code + "0".repeat((8 - code.length % 8) % 8)

    @Test
    fun runLengthsUseTheTableOfTheC() {
        val table = mapOf(
            1 to "00", 2 to "010", 3 to "011", 4 to "1000", 6 to "10100", 9 to "10111", 10 to "1100000", 25 to "1101111",
            26 to "111000000", 34 to "111001000", 50 to "1110110000", 66 to "11110000000", 98 to "111101000000",
            162 to "111110000000000", 674 to "11111100000000000000", 17057 to "11111111111111111111",
        )
        for ((v, code) in table) assertEquals("len $v", padded(code), bits { HbplCodes.putLen(it, v) })
        assertEquals("", bits { HbplCodes.putLen(it, 0) })
        assertEquals("", bits { HbplCodes.putLen(it, 17058) })
    }

    @Test
    fun differencesUseTheTableOfTheC() {
        val table = mapOf(
            0 to "000", 1 to "001", -1 to "010", 2 to "01100", -3 to "01111", 4 to "100000", 15 to "1010111",
            -16 to "110100000", 47 to "110011111", 48 to "1110000000", 127 to "11110101111", -128 to "11111110000",
        )
        for ((v, code) in table) assertEquals("diff $v", padded(code), bits { HbplCodes.putDiff(it, v.toByte()) })
        // A byte difference of +128 wraps to -128, as the C's signed char
        assertEquals(padded("11111110000"), bits { HbplCodes.putDiff(it, 128.toByte()) })
    }

    @Test
    fun bitsPackAcrossBytes() {
        assertEquals("00101011" + "10000000", bits { it.putbits(1, 3); it.putbits(0x0b, 5); it.putbits(1, 1) })
    }

    @Test
    fun paperCodesFollowTheTable() {
        fun code(w: Int, h: Int) = HbplJob.paperCode(w, h)
        assertEquals(4, code(Paper.A4.width, Paper.A4.height))
        assertEquals(0, code(Paper.LETTER.width, Paper.LETTER.height))
        assertEquals(2, code(Paper.LEGAL.width, Paper.LEGAL.height))
        assertEquals(30, code(Paper.A5.width, Paper.A5.height))
        assertEquals(22, code(Paper.B5.width, Paper.B5.height))
        assertEquals(6, code(Paper.EXECUTIVE.width, Paper.EXECUTIVE.height))
        assertEquals(410, code(5100, 7800))
        assertEquals(4, code(4961 + 35, 7016 - 35))
        assertEquals(510, code(4961 + 36, 7016))
        assertEquals(510, code(300, 200))
    }

    @Test
    fun pjlStringsArePrintableAsciiWithoutQuotes() {
        assertEquals("Liste de courses ete", HbplJob.pjlString(" Liste de courses \"été\"\\ "))
        assertEquals("Cafe", HbplJob.pjlString("Café 🎉"))
        assertEquals("", HbplJob.pjlString(null))
        assertEquals("a".repeat(40), HbplJob.pjlString("a".repeat(60)))
        assertEquals("ab", HbplJob.pjlString("a\nb\t"))
    }

    @Test
    fun jobStartsAndEndsWithPjl() {
        val job = HbplJob(false, "Liste \"x\"", "me", LocalDateTime.of(2026, 1, 2, 3, 4, 5))
        job.addPage(256, 64) { _, out -> out.fill(-1) }
        val s = String(job.finish(), Charsets.ISO_8859_1)
        assertTrue(s.startsWith("\u001b%-12345X@PJL SET STRINGCODESET=UTF8\n@PJL COMMENT DATE=01/02/2026\n@PJL COMMENT TIME=03:04:05\n@PJL COMMENT DNAME=Liste x\n"))
        assertTrue(s.contains("@PJL SET RENDERMODE=GRAYSCALE\n"))
        assertTrue(s.contains("@CNAM=My Computer\""))
        assertTrue(s.endsWith("SDB\u001b%-12345X@PJL EOJ\n"))
    }

    @Test
    fun landscapeIsTurnedCounterClockwiseAndCentred() {
        val portrait = Fit.place(595.0, 842.0, Paper.A4, 0)
        assertTrue(!portrait.rotated)
        val land = Fit.place(842.0, 595.0, Paper.A4, Fit.IMAGE_MARGIN)
        assertTrue(land.rotated)
        val m = land.m
        fun map(x: Double, y: Double) = doubleArrayOf(m[0] * x + m[2] * y + m[4], m[1] * x + m[3] * y + m[5])
        // The content's top-left corner lands at the sheet's bottom-left, its top edge up the left side
        val tl = map(0.0, 0.0); val tr = map(842.0, 0.0); val bl = map(0.0, 595.0)
        assertEquals(tl[0], tr[0], 1e-6)
        assertTrue(tr[1] < tl[1])
        assertTrue(bl[0] > tl[0])
        // Within the margins, centred
        assertTrue(tl[0] >= Fit.IMAGE_MARGIN - 1e-6 && tl[1] <= Paper.A4.height - Fit.IMAGE_MARGIN + 1e-6)
        assertEquals(Paper.A4.width - bl[0], tl[0], 1e-6)
        assertEquals(99, Fit.IMAGE_MARGIN) // 4.2 mm at 600 dpi
    }

    @Test
    fun qrModulesAreWholePixels() {
        val n = 33 // version 1 with its quiet zone
        val px = PageGeometry.qrModule(n, Paper.A4.width - 2 * PageGeometry.MARGIN, 10_000)
        assertEquals(PageGeometry.QR_MAX / n, px)
        assertEquals(PageGeometry.QR_MIN / n, PageGeometry.qrModule(n, 5000, 10))
    }

    @Test
    fun rawPrinterDeliversTheWholeJob() {
        val job = ByteArray(3_000_000) { (it * 31 + it / 7).toByte() }
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            var got = ByteArray(0)
            val reader = thread { server.accept().use { got = it.getInputStream().readBytes() } }
            RawPrinter.send(InetAddress.getLoopbackAddress().hostAddress!!, server.localPort, job)
            reader.join(10_000)
            assertArrayEquals(job, got)
        }
    }
}
