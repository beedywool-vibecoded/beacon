package casa.mignon.beacon.nfc

import java.security.MessageDigest

// NXP NTAG21x and MIFARE Ultralight EV1: telling the chip from GET_VERSION, where its configuration
// pages are, the 4-byte password made from what the person types, and the Type 2 memory layout
// (NDEF TLV in pages 4 and up) for writes done page by page after PWD_AUTH. Pure Kotlin: JVM tests.
object Ntag {
    const val GET_VERSION: Byte = 0x60
    const val READ: Byte = 0x30
    const val PWD_AUTH: Byte = 0x1B
    const val FIRST_USER_PAGE = 4

    /** A chip with PWD_AUTH: its name, last user page, and CFG0 page (AUTH0 is its byte 3). */
    data class Chip(val name: String, val lastUserPage: Int, val cfg0: Int) {
        val access get() = cfg0 + 1
        val pwd get() = cfg0 + 2
        val pack get() = cfg0 + 3
        /** Bytes the NDEF TLV can use */
        val userBytes get() = (lastUserPage - FIRST_USER_PAGE + 1) * 4
    }

    /** The chip from its 8-byte GET_VERSION answer, or null when it isn't one with a password. */
    fun identify(v: ByteArray): Chip? {
        if (v.size < 8 || v[1] != 0x04.toByte()) return null // NXP
        val product = v[2].toInt() and 0xFF
        val storage = v[6].toInt() and 0xFF
        return when (product) {
            0x04 -> when (storage) { // NTAG
                0x0B -> Chip("NTAG210", 0x0F, 0x10)
                0x0E -> Chip("NTAG212", 0x23, 0x25)
                0x0F -> Chip("NTAG213", 0x27, 0x29)
                0x11 -> Chip("NTAG215", 0x81, 0x83)
                0x13 -> Chip("NTAG216", 0xE1, 0xE3)
                else -> null
            }
            0x03 -> when (storage) { // MIFARE Ultralight EV1
                0x0B -> Chip("MIFARE Ultralight EV1", 0x0F, 0x10)
                0x0E -> Chip("MIFARE Ultralight EV1", 0x23, 0x25)
                else -> null
            }
            else -> null
        }
    }

    /** The password (4 bytes) and its acknowledge (PACK, 2 bytes) from the typed text. */
    fun secret(text: String): Pair<ByteArray, ByteArray> {
        val h = MessageDigest.getInstance("SHA-256").digest("beacon-pwd:$text".toByteArray(Charsets.UTF_8))
        return h.copyOfRange(0, 4) to h.copyOfRange(4, 6)
    }

    /** AUTH0 (CFG0 byte 3) protects every page from it on; 0xFF and anything past the memory: off. */
    fun isProtected(cfg0Page: ByteArray, chip: Chip): Boolean =
        cfg0Page.size >= 4 && (cfg0Page[3].toInt() and 0xFF) <= chip.lastUserPage + 4

    /** CFG0 with AUTH0 set: from page 4 when protecting, 0xFF to switch it off. Other bytes kept. */
    fun withAuth0(cfg0Page: ByteArray, protect: Boolean): ByteArray =
        cfg0Page.copyOf(4).also { it[3] = if (protect) FIRST_USER_PAGE.toByte() else 0xFF.toByte() }

    /** ACCESS with PROT off: the password guards writing only, so every phone can still read the tag. */
    fun writeOnly(accessPage: ByteArray): ByteArray =
        accessPage.copyOf(4).also { it[0] = (it[0].toInt() and 0x7F).toByte() }

    /** The NDEF message in a Type 2 TLV, padded to whole pages; null when it doesn't fit. */
    fun tlvPages(message: ByteArray, capacity: Int): List<ByteArray>? {
        val out = java.io.ByteArrayOutputStream()
        out.write(0x03)
        if (message.size < 0xFF) out.write(message.size) else { out.write(0xFF); out.write(message.size ushr 8); out.write(message.size and 0xFF) }
        out.write(message)
        out.write(0xFE)
        while (out.size() % 4 != 0) out.write(0)
        val bytes = out.toByteArray()
        if (bytes.size > capacity) return null
        return (bytes.indices step 4).map { bytes.copyOfRange(it, it + 4) }
    }
}
