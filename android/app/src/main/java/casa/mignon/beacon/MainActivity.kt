package casa.mignon.beacon

import android.os.Bundle
import com.getcapacitor.BridgeActivity

// Beacon's UI: Capacitor's WebView around web/dist, with Beacon's native plugin registered first.
class MainActivity : BridgeActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        registerPlugin(BeaconNfcPlugin::class.java)
        super.onCreate(savedInstanceState)
    }
}
