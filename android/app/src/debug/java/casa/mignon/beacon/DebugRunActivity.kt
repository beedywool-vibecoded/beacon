package casa.mignon.beacon

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * Debug builds only: `adb shell am start -n casa.mignon.beacon.debug/casa.mignon.beacon.DebugRunActivity
 * --es casa.mignon.beacon.TEST_PAYLOAD '<id>.<key>'` (or TEST_CHORE). Hands the extras to
 * AutomationActivity, which only the NFC service and Beacon itself may start.
 */
class DebugRunActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(Intent(this, AutomationActivity::class.java).putExtras(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
}
