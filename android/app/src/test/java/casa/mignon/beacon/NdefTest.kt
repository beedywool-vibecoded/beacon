package casa.mignon.beacon

import casa.mignon.beacon.nfc.Hex
import casa.mignon.beacon.nfc.Ndef
import casa.mignon.beacon.nfc.NdefFormatException
import casa.mignon.beacon.nfc.Rec
import casa.mignon.beacon.nfc.Tnf
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NdefTest {
    @Test
    fun uriRecordUsesTheShortestPrefixCode() {
        val r = Ndef.uriRecord("https://www.example.com")
        assertEquals(0x02, r.payload[0].toInt())
        assertEquals("example.com", String(r.payload, 1, r.payload.size - 1))
        assertEquals("https://www.example.com", Ndef.uriOf(r))
        assertEquals(0x05, Ndef.uriRecord("tel:+331").payload[0].toInt())
        assertEquals(0x00, Ndef.uriRecord("spotify:track:1").payload[0].toInt())
    }

    @Test
    fun encodesTheKnownBytesOfAShortUriMessage() {
        // D1 (MB ME SR, well known) 01 type len, 0C payload len, 'U', 04 https://, "beedywool"
        val bytes = Ndef.encode(listOf(Ndef.uriRecord("https://beedywool")))
        assertEquals("D1010A5504626565647977", Hex.of(bytes).substring(0, 22))
    }

    @Test
    fun messagesRoundTrip() {
        val recs = listOf(
            Ndef.uriRecord("https://beedywool.com/a?b=c"),
            Ndef.textRecord("Bonjour à tous", "fr"),
            Ndef.mime("text/vcard", "BEGIN:VCARD".toByteArray()),
            Ndef.external("casa.mignon.beacon:a", "abc.def".toByteArray()),
            Rec(Tnf.MIME, "application/x-big".toByteArray(), ByteArray(300) { it.toByte() }),
        )
        val back = Ndef.parse(Ndef.encode(recs))
        assertEquals(recs, back)
        assertEquals("Bonjour à tous" to "fr", Ndef.textOf(back[1]))
    }

    @Test
    fun longRecordsUseFourByteLengths() {
        val big = Rec(Tnf.MIME, "a/b".toByteArray(), ByteArray(256))
        val bytes = Ndef.encode(listOf(big))
        assertEquals(0, bytes[0].toInt() and 0x10) // not short
        assertEquals(1 + 1 + 4 + 3 + 256, bytes.size)
    }

    @Test
    fun chunkedRecordsAreJoined() {
        // First chunk: MB CF SR, mime "a/b", "he"; second: ME SR unchanged, "llo"
        val bytes = Hex.parse("B203026" + "12F62" + "6865" + "560003" + "6C6C6F")
        val r = Ndef.parse(bytes).single()
        assertEquals("a/b", r.typeText)
        assertEquals("hello", String(r.payload))
    }

    @Test(expected = NdefFormatException::class)
    fun brokenBytesAreRefused() {
        Ndef.parse(Hex.parse("D1010A55"))
    }

    @Test
    fun emptyMessageIsOneEmptyRecord() {
        assertArrayEquals(Hex.parse("D00000"), Ndef.EMPTY_MESSAGE)
        assertNull(Ndef.uriOf(Ndef.parse(Ndef.EMPTY_MESSAGE).single()))
    }
}
