package casa.mignon.beacon.nfc

import android.nfc.FormatException
import android.nfc.NdefMessage
import android.nfc.Tag
import android.nfc.tech.MifareClassic
import android.nfc.tech.MifareUltralight
import android.nfc.tech.NdefFormatable
import java.io.IOException
import android.nfc.tech.Ndef as NdefTech

/** Why an operation failed: `code` for the web side (web/src/lib/nfc.ts ScanErrorCode), a message for people. */
class ScanError(val code: String, message: String) : Exception(message)

/** What a tag holds, the way web/src/lib/nfc.ts `TagInfo` expects it. */
data class TagInfo(
    val uid: String,
    val techs: List<String>,
    val type: String,
    val size: Int?,
    val used: Int?,
    val ndef: Boolean,
    val writable: Boolean,
    val canLock: Boolean,
    val formatable: Boolean,
    val password: String,
    val protected: Boolean,
    val records: List<Decoded>,
    val raw: String,
)

/** One request from the web side (BeaconNfc.scan). */
data class Op(
    val op: String,
    val records: List<Map<String, String>> = emptyList(),
    val raw: String = "",
    val password: String? = null,
    val uid: String? = null,
    val notUid: String? = null,
)

/**
 * Everything done to a tag while it touches the phone, on the reader thread (never the main one).
 * Each technology is connected, used and closed in turn: Android allows one at a time.
 */
object TagOps {
    private val LOST = ScanError("lost", "The tag moved away. Hold it still and try again.")

    fun perform(tag: Tag, op: Op): TagInfo {
        val (before, chip) = inspect(tag)
        if (op.uid != null && op.uid != before.uid) throw ScanError("wrong_tag", "This is another tag.")
        if (op.notUid != null && op.notUid == before.uid) throw ScanError("wrong_tag", "Hold the other tag.")
        when (op.op) {
            "read" -> return before
            "write" -> {
                val msg = try { Records.message(op.records) } catch (e: RecordException) { throw ScanError("io", e.message ?: "Can't write this.") }
                write(tag, msg, before, chip, op.password)
            }
            "writeRaw" -> {
                val msg = try { Hex.parse(op.raw).also { Ndef.parse(it) } } catch (e: Exception) { throw ScanError("io", "Nothing to copy.") }
                write(tag, msg, before, chip, op.password)
            }
            "erase" -> write(tag, Ndef.EMPTY_MESSAGE, before, chip, op.password)
            "lock" -> lock(tag)
            "setPassword" -> setPassword(tag, before, chip, op.password.orEmpty())
            "removePassword" -> removePassword(tag, before, chip, op.password.orEmpty())
            else -> throw ScanError("io", "Unknown request.")
        }
        return inspect(tag).first
    }

    fun inspect(tag: Tag): Pair<TagInfo, Ntag.Chip?> {
        val uid = Hex.of(tag.id ?: ByteArray(0), ":")
        val techs = tag.techList.map { it.substringAfterLast('.') }
        var chip: Ntag.Chip? = null
        var password = "no"
        var protected = false
        MifareUltralight.get(tag)?.let { mu ->
            password = "unknown"
            try {
                mu.connect()
                chip = Ntag.identify(mu.transceive(byteArrayOf(Ntag.GET_VERSION)))
                password = if (chip != null) "yes" else "no"
                chip?.let { c -> protected = Ntag.isProtected(mu.readPages(c.cfg0).copyOfRange(0, 4), c) }
            } catch (e: IOException) {
                // Ultralight and Ultralight C don't answer GET_VERSION: no password feature to offer
            } finally {
                runCatching { mu.close() }
            }
        }
        var size: Int? = null
        var used: Int? = null
        var writable = false
        var canLock = false
        var raw = ByteArray(0)
        var ndefType: String? = null
        val ndef = NdefTech.get(tag)
        if (ndef != null) {
            ndefType = ndef.type
            try {
                ndef.connect()
                size = ndef.maxSize
                writable = ndef.isWritable
                canLock = writable && ndef.canMakeReadOnly()
                raw = ndef.ndefMessage?.toByteArray() ?: ByteArray(0)
            } catch (e: IOException) {
                raw = ndef.cachedNdefMessage?.toByteArray() ?: ByteArray(0)
                size = ndef.maxSize
                writable = ndef.isWritable
            } catch (e: FormatException) {
                raw = ByteArray(0)
            } finally {
                runCatching { ndef.close() }
            }
            used = raw.size
        }
        val formatable = NdefFormatable.get(tag) != null
        val info = TagInfo(
            uid = uid,
            techs = techs,
            type = chip?.name ?: typeName(tag, ndefType, techs),
            size = size,
            used = used,
            ndef = ndef != null,
            writable = writable || (ndef == null && formatable),
            canLock = canLock,
            formatable = ndef == null && formatable,
            password = password,
            protected = protected,
            records = if (raw.isEmpty()) emptyList() else Records.decodeMessage(raw).filter { it.kind != "empty" },
            raw = if (raw.isEmpty() || Records.decodeMessage(raw).all { it.kind == "empty" }) "" else Hex.of(raw),
        )
        return info to chip
    }

    private fun typeName(tag: Tag, ndefType: String?, techs: List<String>): String {
        MifareClassic.get(tag)?.let { mc ->
            return when (mc.size) {
                MifareClassic.SIZE_MINI -> "MIFARE Classic Mini"
                MifareClassic.SIZE_1K -> "MIFARE Classic 1K"
                MifareClassic.SIZE_2K -> "MIFARE Classic 2K"
                MifareClassic.SIZE_4K -> "MIFARE Classic 4K"
                else -> "MIFARE Classic"
            }
        }
        return when (ndefType) {
            NdefTech.NFC_FORUM_TYPE_1 -> "NFC Forum Type 1"
            NdefTech.NFC_FORUM_TYPE_2 -> if ("MifareUltralight" in techs) "MIFARE Ultralight" else "NFC Forum Type 2"
            NdefTech.NFC_FORUM_TYPE_3 -> "NFC Forum Type 3 (FeliCa)"
            NdefTech.NFC_FORUM_TYPE_4 -> "NFC Forum Type 4"
            else -> when {
                "MifareUltralight" in techs -> "MIFARE Ultralight"
                "IsoDep" in techs -> "ISO 14443-4"
                "NfcV" in techs -> "ISO 15693 (NFC-V)"
                "NfcF" in techs -> "FeliCa"
                "NfcB" in techs -> "ISO 14443-B"
                else -> "Unknown chip"
            }
        }
    }

    private fun write(tag: Tag, msg: ByteArray, before: TagInfo, chip: Ntag.Chip?, password: String?) {
        if (before.ndef && !before.writable) throw ScanError("read_only", "This tag is read-only.")
        if (before.protected && chip != null) {
            val pw = password ?: throw ScanError("auth", "This tag has a password.")
            return writePages(tag, chip, msg, pw)
        }
        val message = try { NdefMessage(msg) } catch (e: FormatException) { throw ScanError("io", "Can't write this.") }
        val ndef = NdefTech.get(tag)
        if (ndef != null) {
            try {
                ndef.connect()
                if (msg.size > ndef.maxSize) throw ScanError("too_big", "Too much for this tag: ${msg.size} of ${ndef.maxSize} bytes.")
                ndef.writeNdefMessage(message)
            } catch (e: IOException) {
                throw LOST
            } catch (e: FormatException) {
                throw ScanError("io", "The tag refused it.")
            } finally {
                runCatching { ndef.close() }
            }
            return
        }
        val f = NdefFormatable.get(tag) ?: throw ScanError("unsupported", "This tag can't hold NFC data.")
        try {
            f.connect()
            f.format(message)
        } catch (e: IOException) {
            throw ScanError("unsupported", "This tag couldn't be formatted.")
        } catch (e: FormatException) {
            throw ScanError("unsupported", "This tag couldn't be formatted.")
        } finally {
            runCatching { f.close() }
        }
    }

    private fun lock(tag: Tag) {
        val ndef = NdefTech.get(tag) ?: throw ScanError("unsupported", "This tag can't be made read-only.")
        try {
            ndef.connect()
            if (!ndef.canMakeReadOnly()) throw ScanError("unsupported", "This tag can't be made read-only.")
            if (!ndef.makeReadOnly()) throw ScanError("io", "The tag refused it.")
        } catch (e: IOException) {
            throw LOST
        } finally {
            runCatching { ndef.close() }
        }
    }

    private fun authenticate(mu: MifareUltralight, text: String) {
        val (pwd, pack) = Ntag.secret(text)
        val answer = try { mu.transceive(byteArrayOf(Ntag.PWD_AUTH) + pwd) } catch (e: IOException) { throw ScanError("auth", "Wrong password.") }
        if (answer.size < 2 || !answer.copyOf(2).contentEquals(pack)) throw ScanError("auth", "Wrong password.")
    }

    private fun <T> withUltralight(tag: Tag, block: (MifareUltralight) -> T): T {
        val mu = MifareUltralight.get(tag) ?: throw ScanError("unsupported", "Not supported on this tag.")
        try {
            mu.connect()
            return block(mu)
        } catch (e: ScanError) {
            throw e
        } catch (e: IOException) {
            throw LOST
        } finally {
            runCatching { mu.close() }
        }
    }

    /** After PWD_AUTH, the message goes page by page (Type 2 TLV from page 4). */
    private fun writePages(tag: Tag, chip: Ntag.Chip, msg: ByteArray, password: String) = withUltralight(tag) { mu ->
        authenticate(mu, password)
        val pages = Ntag.tlvPages(msg, chip.userBytes) ?: throw ScanError("too_big", "Too much for this tag.")
        pages.forEachIndexed { i, p -> mu.writePage(Ntag.FIRST_USER_PAGE + i, p) }
    }

    private fun setPassword(tag: Tag, before: TagInfo, chip: Ntag.Chip?, text: String) {
        if (chip == null) throw ScanError("unsupported", "This tag has no password feature.")
        if (!before.writable) throw ScanError("read_only", "This tag is read-only.")
        if (before.protected) throw ScanError("io", "This tag already has a password.")
        if (text.length < 4) throw ScanError("io", "Use 4 characters or more.")
        val (pwd, pack) = Ntag.secret(text)
        withUltralight(tag) { mu ->
            val cfg = mu.readPages(chip.cfg0)
            mu.writePage(chip.pwd, pwd)
            mu.writePage(chip.pack, byteArrayOf(pack[0], pack[1], 0, 0))
            mu.writePage(chip.access, Ntag.writeOnly(cfg.copyOfRange(4, 8)))
            // AUTH0 last: until it is written nothing is protected, so a tag pulled away early stays open
            mu.writePage(chip.cfg0, Ntag.withAuth0(cfg.copyOfRange(0, 4), true))
        }
    }

    private fun removePassword(tag: Tag, before: TagInfo, chip: Ntag.Chip?, text: String) {
        if (chip == null) throw ScanError("unsupported", "This tag has no password feature.")
        if (!before.protected) return
        withUltralight(tag) { mu ->
            authenticate(mu, text)
            val cfg = mu.readPages(chip.cfg0)
            mu.writePage(chip.cfg0, Ntag.withAuth0(cfg.copyOfRange(0, 4), false))
            mu.writePage(chip.pwd, byteArrayOf(-1, -1, -1, -1))
            mu.writePage(chip.pack, byteArrayOf(0, 0, 0, 0))
        }
    }
}
