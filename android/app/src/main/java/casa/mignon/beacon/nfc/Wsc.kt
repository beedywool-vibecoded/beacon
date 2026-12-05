package casa.mignon.beacon.nfc

// Wi-Fi Simple Configuration credentials (Wi-Fi Alliance WSC 2.0, the "application/vnd.wfa.wsc" record
// Android reads to offer joining a network). Only what a phone needs: SSID, security, password.
object Wsc {
    const val MIME = "application/vnd.wfa.wsc"
    private const val CREDENTIAL = 0x100E
    private const val NETWORK_INDEX = 0x1026
    private const val SSID = 0x1045
    private const val AUTH_TYPE = 0x1003
    private const val ENCRYPTION = 0x100F
    private const val NETWORK_KEY = 0x1027
    private const val MAC = 0x1020
    private const val VERSION = 0x104A
    private const val VENDOR_EXT = 0x1049

    private const val AUTH_OPEN = 0x0001
    private const val AUTH_WPA2_PSK = 0x0020
    private const val ENC_NONE = 0x0001
    private const val ENC_AES = 0x0008

    data class Credential(val ssid: String, val password: String, val open: Boolean)

    private fun tlv(out: java.io.ByteArrayOutputStream, type: Int, value: ByteArray) {
        out.write(type ushr 8); out.write(type and 0xFF)
        out.write(value.size ushr 8); out.write(value.size and 0xFF)
        out.write(value)
    }
    private fun u16(v: Int) = byteArrayOf((v ushr 8).toByte(), (v and 0xFF).toByte())

    fun encode(c: Credential): ByteArray {
        val cred = java.io.ByteArrayOutputStream()
        tlv(cred, NETWORK_INDEX, byteArrayOf(1))
        tlv(cred, SSID, c.ssid.toByteArray(Charsets.UTF_8))
        tlv(cred, AUTH_TYPE, u16(if (c.open) AUTH_OPEN else AUTH_WPA2_PSK))
        tlv(cred, ENCRYPTION, u16(if (c.open) ENC_NONE else ENC_AES))
        tlv(cred, NETWORK_KEY, if (c.open) ByteArray(0) else c.password.toByteArray(Charsets.UTF_8))
        tlv(cred, MAC, ByteArray(6) { 0xFF.toByte() })
        val out = java.io.ByteArrayOutputStream()
        tlv(out, VERSION, byteArrayOf(0x10))
        tlv(out, CREDENTIAL, cred.toByteArray())
        // WFA vendor extension: Version2 = 2.0
        tlv(out, VENDOR_EXT, byteArrayOf(0x00, 0x37, 0x2A, 0x00, 0x01, 0x20))
        return out.toByteArray()
    }

    private fun each(bytes: ByteArray, f: (Int, ByteArray) -> Unit) {
        var i = 0
        while (i + 4 <= bytes.size) {
            val type = (bytes[i].toInt() and 0xFF shl 8) or (bytes[i + 1].toInt() and 0xFF)
            val len = (bytes[i + 2].toInt() and 0xFF shl 8) or (bytes[i + 3].toInt() and 0xFF)
            if (i + 4 + len > bytes.size) return
            f(type, bytes.copyOfRange(i + 4, i + 4 + len))
            i += 4 + len
        }
    }

    fun decode(payload: ByteArray): Credential? {
        var found: Credential? = null
        each(payload) { type, value ->
            if (type != CREDENTIAL || found != null) return@each
            var ssid: String? = null
            var key = ""
            var auth = AUTH_WPA2_PSK
            each(value) { t, v ->
                when (t) {
                    SSID -> ssid = String(v, Charsets.UTF_8)
                    NETWORK_KEY -> key = String(v, Charsets.UTF_8)
                    AUTH_TYPE -> if (v.size == 2) auth = (v[0].toInt() and 0xFF shl 8) or (v[1].toInt() and 0xFF)
                }
            }
            ssid?.let { found = Credential(it, key, auth == AUTH_OPEN) }
        }
        return found
    }
}
