package casa.mignon.beacon

import casa.mignon.beacon.nfc.Hex
import casa.mignon.beacon.nfc.Ntag
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NtagTest {
    @Test
    fun identifiesNtagsFromGetVersion() {
        // NXP datasheets: header, vendor 04, type 04 NTAG, subtype 02, major 01, minor 00, size, protocol 03
        assertEquals("NTAG213", Ntag.identify(Hex.parse("0004040201000F03"))?.name)
        val n215 = Ntag.identify(Hex.parse("0004040201001103"))!!
        assertEquals("NTAG215", n215.name)
        assertEquals(0x83, n215.cfg0); assertEquals(0x85, n215.pwd); assertEquals(0x86, n215.pack)
        assertEquals(504, n215.userBytes)
        assertEquals(888, Ntag.identify(Hex.parse("0004040201001303"))!!.userBytes)
        assertEquals("MIFARE Ultralight EV1", Ntag.identify(Hex.parse("0004030101000B03"))?.name)
        assertNull(Ntag.identify(Hex.parse("0005040201000F03"))) // not NXP
        assertNull(Ntag.identify(Hex.parse("0004")))
    }

    @Test
    fun passwordIsStableAndSaltedByText() {
        val (a, packA) = Ntag.secret("garage")
        val (b, _) = Ntag.secret("garage")
        assertArrayEquals(a, b)
        assertEquals(4, a.size); assertEquals(2, packA.size)
        assertNotEquals(Hex.of(a), Hex.of(Ntag.secret("garagE").first))
    }

    @Test
    fun auth0AndAccessPages() {
        val chip = Ntag.identify(Hex.parse("0004040201000F03"))!!
        val off = Hex.parse("040000FF")
        assertFalse(Ntag.isProtected(off, chip))
        val on = Ntag.withAuth0(off, true)
        assertEquals("04000004", Hex.of(on))
        assertTrue(Ntag.isProtected(on, chip))
        assertEquals("040000FF", Hex.of(Ntag.withAuth0(on, false)))
        // PROT (bit 7) cleared: reading stays open, other ACCESS bits kept
        assertEquals("40000000", Hex.of(Ntag.writeOnly(Hex.parse("C0000000"))))
    }

    @Test
    fun tlvPagesFitTheMemory() {
        val msg = ByteArray(10) { 1 }
        val pages = Ntag.tlvPages(msg, 144)!!
        assertEquals("030A0101", Hex.of(pages[0]))
        val flat = pages.reduce { x, y -> x + y }
        assertEquals(0xFE.toByte(), flat[12])
        assertEquals(0, flat.size % 4)
        assertNull(Ntag.tlvPages(ByteArray(200), 144))
        // Three-byte length from 255 bytes on
        assertEquals("03FF0100", Hex.of(Ntag.tlvPages(ByteArray(256), 504)!![0]))
    }
}
