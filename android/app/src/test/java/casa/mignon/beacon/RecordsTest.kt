package casa.mignon.beacon

import casa.mignon.beacon.nfc.Ndef
import casa.mignon.beacon.nfc.RecordException
import casa.mignon.beacon.nfc.Records
import casa.mignon.beacon.nfc.Tnf
import casa.mignon.beacon.nfc.Wsc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordsTest {
    private fun roundTrip(spec: Map<String, String>) = Records.decodeMessage(Records.message(listOf(spec))).single()

    @Test
    fun linkTextPhoneSmsEmail() {
        assertEquals(mapOf("url" to "https://beedywool.com"), roundTrip(mapOf("type" to "url", "url" to "https://beedywool.com")).fields)
        assertEquals("Hello", roundTrip(mapOf("type" to "text", "text" to "Hello")).fields["text"])
        assertEquals("+33612345678", roundTrip(mapOf("type" to "phone", "number" to "+33 6 12 34 56 78")).fields["number"])
        val sms = roundTrip(mapOf("type" to "sms", "number" to "0612", "body" to "On my way & late"))
        assertEquals("sms", sms.kind)
        assertEquals(mapOf("number" to "0612", "body" to "On my way & late"), sms.fields)
        val mail = roundTrip(mapOf("type" to "email", "to" to "a@b.fr", "subject" to "Hi there", "body" to "1+1=2"))
        assertEquals(mapOf("to" to "a@b.fr", "subject" to "Hi there", "body" to "1+1=2"), mail.fields)
    }

    @Test
    fun smsUsesPercentTwentyForSpaces() {
        val r = Records.fromSpec(mapOf("type" to "sms", "number" to "0612", "body" to "a b"))
        assertEquals("sms:0612?body=a%20b", Ndef.uriOf(r))
    }

    @Test
    fun wifiRoundTripsAndOpenNetworksHaveNoKey() {
        val w = roundTrip(mapOf("type" to "wifi", "ssid" to "Maison", "password" to "secret123", "auth" to "WPA"))
        assertEquals(mapOf("ssid" to "Maison", "password" to "secret123", "auth" to "WPA"), w.fields)
        val open = Records.fromSpec(mapOf("type" to "wifi", "ssid" to "Cafe", "password" to "ignored", "auth" to "OPEN"))
        assertEquals(Wsc.MIME, open.typeText)
        assertEquals(Wsc.Credential("Cafe", "", true), Wsc.decode(open.payload))
    }

    @Test
    fun wifiPayloadHasTheCredentialTlvAndroidReads() {
        val p = Wsc.encode(Wsc.Credential("AB", "12345678", false))
        // Version TLV first, then 0x100E credential
        assertEquals(0x10, p[0].toInt()); assertEquals(0x4A, p[1].toInt())
        assertEquals(0x10, p[5].toInt()); assertEquals(0x0E, p[6].toInt())
    }

    @Test
    fun contactIsAVcardWithEscapes() {
        val c = roundTrip(mapOf("type" to "contact", "name" to "Dupont, Jean", "phone" to "+33 1", "email" to "j@d.fr", "org" to "ACME"))
        assertEquals("contact", c.kind)
        assertEquals(mapOf("name" to "Dupont, Jean", "phone" to "+33 1", "email" to "j@d.fr", "org" to "ACME"), c.fields)
        assertTrue(Records.vcard("A;B", "", "", "").contains("FN:A\\;B"))
    }

    @Test
    fun appIsAnAndroidApplicationRecord() {
        val r = Records.fromSpec(mapOf("type" to "app", "package" to "com.spotify.music"))
        assertEquals(Tnf.EXTERNAL, r.tnf)
        assertEquals("android.com:pkg", r.typeText)
        assertEquals(mapOf("package" to "com.spotify.music"), Records.decode(r).fields)
    }

    @Test
    fun beaconRecordCarriesIdAndKeyButDecodesTheIdOnly() {
        val r = Records.fromSpec(mapOf("type" to "beacon", "id" to "a1b2c3", "key" to "00112233445566778899aabb"))
        assertEquals("casa.mignon.beacon:a", r.typeText)
        assertEquals("a1b2c3" to "00112233445566778899aabb", Records.beaconPayload(r))
        assertEquals(mapOf("id" to "a1b2c3"), Records.decode(r).fields)
        assertNull(Records.beaconPayload(Ndef.external("casa.mignon.beacon:a", "nodot".toByteArray())))
    }

    @Test
    fun severalRecordsOnOneTag() {
        val msg = Records.message(listOf(mapOf("type" to "url", "url" to "https://a.fr"), mapOf("type" to "app", "package" to "fr.a.app")))
        assertEquals(listOf("url", "app"), Records.decodeMessage(msg).map { it.kind })
    }

    @Test
    fun badInputSaysWhatIsWrong() {
        val cases = listOf(
            mapOf("type" to "url", "url" to "not a link") to "This link is not valid.",
            mapOf("type" to "wifi", "ssid" to "") to "Type the network name.",
            mapOf("type" to "phone", "number" to "x") to "Type a phone number.",
            mapOf("type" to "app", "package" to "spotify") to "Choose an app.",
            mapOf("type" to "beacon", "id" to "zz", "key" to "k") to "This automation is not saved.",
            mapOf("type" to "nope") to "Beacon can't write this kind of record.",
        )
        for ((spec, message) in cases) {
            try { Records.fromSpec(spec); throw AssertionError("accepted $spec") } catch (e: RecordException) { assertEquals(message, e.message) }
        }
    }

    @Test
    fun otherRecordsStillDecode() {
        assertEquals("mime", Records.decode(Ndef.mime("image/png", ByteArray(2))).kind)
        assertEquals("external", Records.decode(Ndef.external("example.com:x", ByteArray(1))).kind)
        assertEquals("empty", Records.decodeMessage(Ndef.EMPTY_MESSAGE).single().kind)
        // Smart poster with a title around a link
        val sp = Ndef.encode(listOf(Ndef.uriRecord("https://x.fr"), Ndef.textRecord("X")))
        val poster = casa.mignon.beacon.nfc.Rec(Tnf.WELL_KNOWN, "Sp".toByteArray(), sp)
        assertEquals(mapOf("url" to "https://x.fr", "title" to "X"), Records.decode(poster).fields)
    }
}
