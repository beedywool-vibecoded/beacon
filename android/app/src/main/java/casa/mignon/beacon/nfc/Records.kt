package casa.mignon.beacon.nfc

// Beacon's records both ways: the Write page's specs (web/src/lib/records.ts, as string maps) into NDEF
// records, and any tag's records into a kind and fields the web side shows. Pure Kotlin: JVM tests.

/** A record read off a tag, the way web/src/lib/records.ts `DecodedRecord` expects it. */
data class Decoded(val kind: String, val fields: Map<String, String>)

class RecordException(message: String) : Exception(message)

object Records {
    /** The external type of an automation record: "casa.mignon.beacon:a", payload "<id>.<key>". */
    const val BEACON_TYPE = "casa.mignon.beacon:a"
    /** A chore's record: "casa.mignon.beacon:c", payload "<id>.<key>" (tapped: the chore is done). */
    const val CHORE_TYPE = "casa.mignon.beacon:c"
    /** Android Application Record: the package that handles the tag. */
    const val AAR_TYPE = "android.com:pkg"

    fun fromSpec(spec: Map<String, String>): Rec {
        fun f(name: String) = spec[name]?.trim().orEmpty()
        return when (spec["type"]) {
            "url" -> {
                val url = f("url")
                if (!Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:.+").matches(url)) throw RecordException("This link is not valid.")
                Ndef.uriRecord(url)
            }
            "text" -> {
                val text = spec["text"].orEmpty()
                if (text.isBlank()) throw RecordException("Type some text.")
                Ndef.textRecord(text)
            }
            "wifi" -> {
                val ssid = f("ssid")
                if (ssid.isEmpty()) throw RecordException("Type the network name.")
                val open = spec["auth"] == "OPEN"
                Ndef.mime(Wsc.MIME, Wsc.encode(Wsc.Credential(ssid, if (open) "" else spec["password"].orEmpty(), open)))
            }
            "contact" -> {
                if (f("name").isEmpty()) throw RecordException("Type a name.")
                Ndef.mime("text/vcard", vcard(f("name"), f("phone"), f("email"), f("org")).toByteArray(Charsets.UTF_8))
            }
            "phone" -> Ndef.uriRecord("tel:" + phone(f("number")))
            "sms" -> {
                val body = spec["body"].orEmpty()
                Ndef.uriRecord("sms:" + phone(f("number")) + if (body.isNotEmpty()) "?body=" + enc(body) else "")
            }
            "email" -> {
                val to = f("to")
                if (!to.contains('@')) throw RecordException("Type an e-mail address.")
                val q = listOfNotNull(
                    spec["subject"]?.takeIf { it.isNotEmpty() }?.let { "subject=" + enc(it) },
                    spec["body"]?.takeIf { it.isNotEmpty() }?.let { "body=" + enc(it) },
                ).joinToString("&")
                Ndef.uriRecord("mailto:$to" + if (q.isNotEmpty()) "?$q" else "")
            }
            "app" -> {
                val pkg = f("package")
                if (!Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$").matches(pkg)) throw RecordException("Choose an app.")
                Ndef.external(AAR_TYPE, pkg.toByteArray(Charsets.US_ASCII))
            }
            "beacon" -> {
                val id = f("id"); val key = f("key")
                if (!Regex("^[0-9a-f]{4,64}$").matches(id) || !Regex("^[0-9a-f]{8,128}$").matches(key)) {
                    throw RecordException("This automation is not saved.")
                }
                Ndef.external(BEACON_TYPE, "$id.$key".toByteArray(Charsets.US_ASCII))
            }
            "chore" -> {
                val id = f("id"); val key = f("key")
                if (!Regex("^[0-9a-f]{4,64}$").matches(id) || !Regex("^[0-9a-f]{8,128}$").matches(key)) {
                    throw RecordException("This chore is not saved.")
                }
                Ndef.external(CHORE_TYPE, "$id.$key".toByteArray(Charsets.US_ASCII))
            }
            else -> throw RecordException("Beacon can't write this kind of record.")
        }
    }

    fun message(specs: List<Map<String, String>>): ByteArray {
        if (specs.isEmpty()) throw RecordException("Add something to write.")
        return Ndef.encode(specs.map(::fromSpec))
    }

    /** The id and key an automation record carries, or null for any other record. */
    fun beaconPayload(rec: Rec): Pair<String, String>? = idKey(rec, BEACON_TYPE)

    /** The id and key a chore record carries. */
    fun chorePayload(rec: Rec): Pair<String, String>? = idKey(rec, CHORE_TYPE)

    private fun idKey(rec: Rec, kind: String): Pair<String, String>? {
        if (rec.tnf != Tnf.EXTERNAL || rec.typeText != kind) return null
        val text = String(rec.payload, Charsets.US_ASCII)
        val dot = text.indexOf('.')
        if (dot <= 0 || dot == text.lastIndex) return null
        return text.substring(0, dot) to text.substring(dot + 1)
    }

    fun decode(rec: Rec): Decoded {
        val type = rec.typeText
        return when (rec.tnf) {
            Tnf.EMPTY -> Decoded("empty", emptyMap())
            Tnf.WELL_KNOWN, Tnf.URI -> when {
                Ndef.uriOf(rec) != null -> decodeUri(Ndef.uriOf(rec)!!)
                type == "T" -> Decoded("text", mapOf("text" to (Ndef.textOf(rec)?.first ?: "")))
                type == "Sp" -> smartPoster(rec)
                else -> Decoded("unknown", mapOf("type" to type))
            }
            Tnf.MIME -> when (type.lowercase()) {
                Wsc.MIME -> Wsc.decode(rec.payload)?.let {
                    Decoded("wifi", mapOf("ssid" to it.ssid, "password" to it.password, "auth" to if (it.open) "OPEN" else "WPA"))
                } ?: Decoded("mime", mapOf("mime" to type))
                "text/vcard", "text/x-vcard" -> Decoded("contact", parseVcard(String(rec.payload, Charsets.UTF_8)))
                else -> Decoded("mime", mapOf("mime" to type))
            }
            Tnf.EXTERNAL -> when {
                type == AAR_TYPE -> Decoded("app", mapOf("package" to String(rec.payload, Charsets.US_ASCII)))
                beaconPayload(rec) != null -> Decoded("beacon", mapOf("id" to beaconPayload(rec)!!.first))
                chorePayload(rec) != null -> Decoded("chore", mapOf("id" to chorePayload(rec)!!.first))
                else -> Decoded("external", mapOf("type" to type))
            }
            else -> Decoded("unknown", mapOf("type" to type))
        }
    }

    fun decodeMessage(bytes: ByteArray): List<Decoded> = try {
        Ndef.parse(bytes).map(::decode)
    } catch (e: NdefFormatException) {
        emptyList()
    }

    private fun smartPoster(rec: Rec): Decoded {
        val inner = try { Ndef.parse(rec.payload) } catch (e: NdefFormatException) { return Decoded("unknown", mapOf("type" to "Sp")) }
        val uri = inner.firstNotNullOfOrNull { Ndef.uriOf(it) } ?: return Decoded("unknown", mapOf("type" to "Sp"))
        val d = decodeUri(uri)
        val title = inner.firstNotNullOfOrNull { Ndef.textOf(it)?.first }
        return if (title != null) d.copy(fields = d.fields + ("title" to title)) else d
    }

    private fun decodeUri(uri: String): Decoded {
        val lower = uri.lowercase()
        return when {
            lower.startsWith("tel:") -> Decoded("phone", mapOf("number" to dec(uri.substring(4))))
            lower.startsWith("sms:") || lower.startsWith("smsto:") -> {
                val rest = uri.substringAfter(':')
                val q = query(rest.substringAfter('?', ""))
                Decoded("sms", mapOf("number" to dec(rest.substringBefore('?')), "body" to (q["body"] ?: "")))
            }
            lower.startsWith("mailto:") -> {
                val rest = uri.substring(7)
                val q = query(rest.substringAfter('?', ""))
                Decoded("email", mapOf("to" to dec(rest.substringBefore('?')), "subject" to (q["subject"] ?: ""), "body" to (q["body"] ?: "")))
            }
            else -> Decoded("url", mapOf("url" to uri))
        }
    }

    private fun phone(n: String): String {
        val p = n.filter { it.isDigit() || it == '+' }
        if (p.length < 3) throw RecordException("Type a phone number.")
        return p
    }

    /** Percent-encoding for URI parts (spaces as %20, not +). */
    fun enc(s: String): String = java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    private fun dec(s: String): String = try { java.net.URLDecoder.decode(s.replace("+", "%2B"), "UTF-8") } catch (e: IllegalArgumentException) { s }
    private fun query(q: String): Map<String, String> = q.split('&').filter { it.contains('=') }
        .associate { it.substringBefore('=').lowercase() to dec(it.substringAfter('=')) }

    private fun esc(s: String) = s.replace("\\", "\\\\").replace(",", "\\,").replace(";", "\\;").replace("\n", "\\n")
    private fun unesc(s: String) = s.replace("\\n", "\n").replace("\\N", "\n").replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\")

    fun vcard(name: String, phone: String, email: String, org: String): String {
        val lines = mutableListOf("BEGIN:VCARD", "VERSION:3.0", "FN:${esc(name)}", "N:;${esc(name)};;;")
        if (phone.isNotEmpty()) lines += "TEL:${esc(phone)}"
        if (email.isNotEmpty()) lines += "EMAIL:${esc(email)}"
        if (org.isNotEmpty()) lines += "ORG:${esc(org)}"
        lines += "END:VCARD"
        return lines.joinToString("\r\n", postfix = "\r\n")
    }

    fun parseVcard(text: String): Map<String, String> {
        // Unfold continued lines (RFC 6350 3.2), then read the first value of each property we show
        val lines = text.replace(Regex("\r?\n[ \t]"), "").split(Regex("\r?\n"))
        val out = mutableMapOf("name" to "", "phone" to "", "email" to "", "org" to "")
        for (line in lines) {
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val prop = line.substring(0, colon).substringBefore(';').uppercase()
            val value = unesc(line.substring(colon + 1))
            val key = when (prop) { "FN" -> "name"; "TEL" -> "phone"; "EMAIL" -> "email"; "ORG" -> "org"; else -> null } ?: continue
            if (out[key].isNullOrEmpty()) out[key] = if (key == "org") value.substringBefore(';') else value
        }
        return out
    }
}
