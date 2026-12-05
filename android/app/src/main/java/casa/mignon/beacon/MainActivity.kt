package casa.mignon.beacon

import android.content.Intent
import android.os.Bundle
import casa.mignon.beacon.alarms.AlarmService
import casa.mignon.beacon.alarms.Alarms
import casa.mignon.beacon.chores.Chores
import com.getcapacitor.BridgeActivity
import org.json.JSONObject

// Beacon's UI: Capacitor's WebView around web/dist, with Beacon's native plugin registered first.
// A notification may open it at a page (EXTRA_PATH, "/chores"): asked by the web side once loaded
// (`BeaconNfc.pendingPath`), or sent as a `beacon:open` window event when Beacon is already open.
class MainActivity : BridgeActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        registerPlugin(BeaconNfcPlugin::class.java)
        super.onCreate(savedInstanceState)
        pendingPath = intent?.getStringExtra(EXTRA_PATH)
        // The chore alarm, the alarm clock and the chore notifications, in case Android dropped them (an app update clears alarms)
        Thread {
            runCatching { Chores.sync(applicationContext) }
            runCatching { Alarms.sync(applicationContext) }
        }.start()
    }

    // An alarm ringing: its screen comes to the front (only there does its tag stop it)
    override fun onResume() {
        super.onResume()
        if (AlarmService.recover(this)) AlarmService.open(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val path = intent.getStringExtra(EXTRA_PATH) ?: return
        bridge?.triggerWindowJSEvent("beacon:open", JSONObject().put("path", path).toString())
    }

    companion object {
        const val EXTRA_PATH = "casa.mignon.beacon.PATH"
        @Volatile var pendingPath: String? = null
    }
}
