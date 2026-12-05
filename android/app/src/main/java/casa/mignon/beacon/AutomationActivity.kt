package casa.mignon.beacon

import android.app.Activity
import android.content.Intent
import android.nfc.NdefMessage
import android.nfc.NfcAdapter
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import casa.mignon.beacon.automation.ActionRunner
import casa.mignon.beacon.automation.Automations
import casa.mignon.beacon.nfc.Hex
import casa.mignon.beacon.nfc.Ndef
import casa.mignon.beacon.nfc.Records

/**
 * A tag written with an automation (external record casa.mignon.beacon:a, payload "<id>.<key>")
 * touched the phone: Android starts this activity from the NDEF_DISCOVERED filter, even with Beacon
 * closed. It is transparent, never starts the WebView, runs the actions, says the automation's name
 * in a toast and finishes. No service, no wakelock, nothing left running.
 */
class AutomationActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        val payload = payloadOf(intent)
        val uid = intent.getByteArrayExtra(NfcAdapter.EXTRA_ID)?.let { Hex.of(it, ":") }.orEmpty()
        if (uid.isNotEmpty()) Store.noteScan(this, uid)
        if (payload == null) return finish()
        val automation = Automations.find(Automations.parse(Store.get(this, Automations.KEY)), payload.first, payload.second)
        if (automation == null) {
            Toast.makeText(this, getString(R.string.automation_missing), Toast.LENGTH_SHORT).show()
            return finish()
        }
        ActionRunner(this).run(automation.actions) {
            Toast.makeText(this, automation.name, Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun payloadOf(intent: Intent): Pair<String, String>? {
        val messages = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES, NdefMessage::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES)?.filterIsInstance<NdefMessage>()?.toTypedArray()
        }
        messages?.forEach { m ->
            runCatching { Ndef.parse(m.toByteArray()) }.getOrNull()?.forEach { r -> Records.beaconPayload(r)?.let { return it } }
        }
        // Debug builds only: `adb shell am start` can't build an NdefMessage, so the payload may come as
        // a string extra (README, "Testing without a tag")
        if (BuildConfig.DEBUG) {
            intent.getStringExtra(EXTRA_TEST_PAYLOAD)?.let { p ->
                val dot = p.indexOf('.')
                if (dot > 0) return p.substring(0, dot) to p.substring(dot + 1)
            }
        }
        return null
    }

    companion object {
        const val EXTRA_TEST_PAYLOAD = "casa.mignon.beacon.TEST_PAYLOAD"
    }
}
