package casa.mignon.beacon

import android.app.Activity
import android.content.Intent
import android.nfc.NdefMessage
import android.nfc.NfcAdapter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import casa.mignon.beacon.alarms.AlarmService
import casa.mignon.beacon.automation.Automation
import casa.mignon.beacon.automation.Runner
import casa.mignon.beacon.automation.Steps
import casa.mignon.beacon.chores.Chores
import casa.mignon.beacon.nfc.Decoded
import casa.mignon.beacon.nfc.Hex
import casa.mignon.beacon.nfc.Ndef
import casa.mignon.beacon.nfc.Rec
import casa.mignon.beacon.nfc.Records
import casa.mignon.beacon.ui.Notifier
import casa.mignon.beacon.ui.PopupActivity
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Runs automations and marks chores done with Beacon's UI closed: started by a tag carrying Beacon's
 * record (casa.mignon.beacon:a for an automation, :c for a chore, payload "<id>.<key>") through the
 * NDEF_DISCOVERED filter, or by a notification's button and "Run this automation?" (EXTRA_RUN). It is
 * transparent and lets touches through while steps run (the phone stays usable), never starts the
 * WebView, and finishes when the last run is over. No service, no wakelock.
 */
class AutomationActivity : Activity() {
    private var running = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Nothing to see or touch: taps go to whatever is under it
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        intent.getIntExtra(EXTRA_DISMISS, -1).takeIf { it >= 0 }?.let { Notifier.cancelConfirm(this, it); return finishIfIdle() }

        val records = recordsOf(intent)
        val uid = intent.getByteArrayExtra(NfcAdapter.EXTRA_ID)?.let { Hex.of(it, ":") }.orEmpty()
        if (uid.isNotEmpty()) Store.noteScan(this, uid)
        // An alarm ringing with its screen elsewhere: its tag stops it (the tag's own steps still run)
        if (uid.isNotEmpty() && AlarmService.tagStops(this, uid)) AlarmService.stop(this)

        // A chore's tag: done now, its timer restarts
        val chore = records.firstNotNullOfOrNull { Records.chorePayload(it) } ?: debug(intent, EXTRA_TEST_CHORE)
        if (chore != null) choreDone(chore.first, chore.second)

        val fromRun = intent.getStringExtra(EXTRA_RUN)?.let(::split)
        val payload = records.firstNotNullOfOrNull { Records.beaconPayload(it) } ?: fromRun ?: debug(intent, EXTRA_TEST_PAYLOAD)
        if (payload == null) return finishIfIdle()
        val source = if (fromRun != null) intent.getStringExtra(EXTRA_SOURCE) ?: "button" else "tag"
        if (source == "confirm") Notifier.cancelConfirm(this, confirmId(payload.first))

        val automation = Steps.find(Steps.parseAll(Store.get(this, Steps.KEY)), payload.first, payload.second)
        if (automation == null) {
            Toast.makeText(this, getString(R.string.automation_missing), Toast.LENGTH_SHORT).show()
            return finishIfIdle()
        }
        // Asks first: the tag only shows the question; Run comes back here with source "confirm"
        if (source == "tag" && automation.confirm != "none") {
            val p = "${automation.id}.${automation.key}"
            if (automation.confirm == "popup") PopupActivity.confirm(this, automation.name, automation.icon, p)
            else Notifier.confirm(this, confirmId(automation.id), automation.name, automation.icon, p)
            return finishIfIdle()
        }
        run(automation, source, tagValues(uid, records))
    }

    private fun run(a: Automation, source: String, tag: Map<String, String>) {
        running++
        Runner.run(applicationContext, a, source, foreground = true, tag = tag) { done ->
            runOnUiThread {
                // Silent when all went well: only the automation's own Show steps say something. A
                // failure leaves a notification (tap: the run log says which step), never a toast.
                if (!done.ok) Notifier.failed(applicationContext, a.id, a.name, a.icon)
                running--
                finishIfIdle()
            }
        }
    }

    private fun finishIfIdle() {
        if (running <= 0 && !isFinishing) finish()
    }

    private fun choreDone(id: String, key: String) {
        val c = Chores.find(this, id)
        if (c == null || !MessageDigest.isEqual(c.key.toByteArray(), key.toByteArray())) {
            Toast.makeText(this, "This tag's chore is not on this phone.", Toast.LENGTH_SHORT).show()
            return
        }
        Thread { Chores.markDone(applicationContext, id) }.start()
        Toast.makeText(this, "${c.name}: done", Toast.LENGTH_SHORT).show()
    }

    private fun recordsOf(intent: Intent): List<Rec> {
        val messages = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES, NdefMessage::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES)?.filterIsInstance<NdefMessage>()?.toTypedArray()
        }
        return messages?.flatMap { m -> runCatching { Ndef.parse(m.toByteArray()) }.getOrDefault(emptyList()) }.orEmpty()
    }

    /** {tag.uid}, {tag.text} and what "Show the tag" lists (every record but Beacon's own). */
    private fun tagValues(uid: String, records: List<Rec>): Map<String, String> {
        val decoded = records.map(Records::decode).filter { it.kind != "beacon" && it.kind != "chore" && it.kind != "empty" }
        val out = mutableMapOf("tag.uid" to uid)
        decoded.firstOrNull { it.kind == "text" }?.let { out["tag.text"] = it.fields["text"].orEmpty() }
        val rows = JSONArray()
        if (uid.isNotEmpty()) rows.put(row("Tag ID", uid, "contactless"))
        decoded.forEach { rows.put(rowOf(it)) }
        out["tag.rows"] = rows.toString()
        return out
    }

    private fun row(title: String, value: String, icon: String) = JSONObject().put("title", title).put("value", value).put("icon", icon)

    private fun rowOf(d: Decoded): JSONObject {
        val f = d.fields
        return when (d.kind) {
            "text" -> row("Text", f["text"].orEmpty(), "text")
            "url" -> row("Link", f["url"].orEmpty(), "link")
            "wifi" -> row("Wi-Fi ${f["ssid"].orEmpty()}", f["password"].orEmpty().ifEmpty { "No password" }, "wifi")
            "contact" -> row(f["name"].orEmpty().ifEmpty { "Contact" }, listOf(f["phone"], f["email"]).filterNot { it.isNullOrEmpty() }.joinToString("\n"), "contact")
            "phone" -> row("Call", f["phone"].orEmpty(), "call")
            "sms" -> row("Message to ${f["phone"].orEmpty()}", f["text"].orEmpty(), "sms")
            "email" -> row("E-mail", f["to"].orEmpty().ifEmpty { f["email"].orEmpty() }, "mail")
            "app" -> row("Opens an app", f["package"].orEmpty(), "apps")
            else -> row(d.kind.replaceFirstChar { it.uppercase() }, f.values.joinToString(" "), "info")
        }
    }

    private fun split(p: String): Pair<String, String>? {
        val dot = p.indexOf('.')
        return if (dot > 0 && dot < p.lastIndex) p.substring(0, dot) to p.substring(dot + 1) else null
    }

    // Debug builds only: `adb shell am start` can't build an NdefMessage, so the payload may come as a
    // string extra (README, "Testing without a tag")
    private fun debug(intent: Intent, extra: String): Pair<String, String>? =
        if (BuildConfig.DEBUG) intent.getStringExtra(extra)?.let(::split) else null

    companion object {
        const val EXTRA_TEST_PAYLOAD = "casa.mignon.beacon.TEST_PAYLOAD"
        const val EXTRA_TEST_CHORE = "casa.mignon.beacon.TEST_CHORE"
        /** "<id>.<key>" of an automation to run (a notification's button, "Run this automation?") */
        const val EXTRA_RUN = "casa.mignon.beacon.RUN"
        /** "button" or "confirm", for the run log */
        const val EXTRA_SOURCE = "casa.mignon.beacon.SOURCE"
        /** Cancel on "Run this automation?": just closes the notification */
        const val EXTRA_DISMISS = "casa.mignon.beacon.DISMISS"

        fun confirmId(automationId: String) = automationId.hashCode() and 0x3fffffff
    }
}
