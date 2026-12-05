package casa.mignon.beacon.automation

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.BatteryManager
import java.time.ZonedDateTime

/** Conditions' answers from the phone. Each is read when a condition asks, nothing is watched. */
class AndroidSensors(private val c: Context) : Sensors {
    override fun now(): ZonedDateTime = ZonedDateTime.now()

    /** Android hides the network's name without location access (and location on): null then. */
    override fun wifiSsid(): String? {
        // WifiManager's (deprecated) answer: ConnectivityManager's WifiInfo comes without the name unless
        // a network callback asks for location info, which would mean watching the network
        @Suppress("DEPRECATION")
        val info: WifiInfo? = c.applicationContext.getSystemService(WifiManager::class.java).connectionInfo
        val ssid = info?.ssid?.trim('"') ?: return null
        return if (ssid.isEmpty() || ssid == WifiManager.UNKNOWN_SSID.trim('<', '>') || ssid == "<unknown ssid>") null else ssid
    }

    private fun batteryIntent(): Intent? = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

    override fun battery(): Int = c.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

    override fun charging(): Boolean {
        val status = batteryIntent()?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        return status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    }

    override fun headphones(): Boolean {
        val types = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLE_HEADSET,
        )
        return c.getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in types }
    }

    override fun dndOn(): Boolean =
        c.getSystemService(NotificationManager::class.java).currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL
}
