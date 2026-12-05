package casa.mignon.beacon.automation

import android.app.Activity
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings

/**
 * Runs an automation's actions, in order, from an activity in front (the transparent automation
 * activity, or Beacon's own for "Try it now"): Android lets a foreground activity open apps, panels
 * and settings. What Android forbids apps to switch directly (Wi-Fi, Bluetooth) opens its panel;
 * Do Not Disturb and silent mode need notification policy access, else its settings page opens.
 * Nothing keeps running afterwards: no service, no wakelock.
 */
class ActionRunner(private val activity: Activity) {
    private val notes = mutableListOf<String>()
    private val main = Handler(Looper.getMainLooper())

    /** Runs every action, then calls `done` on the main thread with one short line per action. */
    fun run(actions: List<Action>, done: (List<String>) -> Unit) {
        fun step(i: Int) {
            if (i >= actions.size) return done(notes)
            val a = actions[i]
            try {
                if (a.type == "flashlight") return flashlight(a.str("mode")) { step(i + 1) }
                runOne(a)
            } catch (e: SecurityException) {
                notes += "Not allowed: ${a.type}"
            } catch (e: ActivityNotFoundException) {
                notes += "Nothing opens this: ${a.type}"
            } catch (e: RuntimeException) {
                notes += "Failed: ${a.type}"
            }
            step(i + 1)
        }
        step(0)
    }

    private fun start(intent: Intent) {
        activity.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun runOne(a: Action) {
        when (a.type) {
            "open_app" -> {
                val launch = activity.packageManager.getLaunchIntentForPackage(a.str("package"))
                if (launch == null) notes += "App not installed" else { start(launch); notes += "Opened ${a.str("label").ifEmpty { a.str("package") }}" }
            }
            "open_url" -> { start(Intent(Intent.ACTION_VIEW, Uri.parse(a.str("url")))); notes += "Opened link" }
            "wifi" -> {
                start(if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_WIFI) else Intent(Settings.ACTION_WIFI_SETTINGS))
                notes += "Wi-Fi panel"
            }
            "bluetooth" -> { start(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); notes += "Bluetooth settings" }
            "dnd" -> dnd(a.str("mode"))
            "ringer" -> ringer(a.str("mode"))
            "volume" -> volume(a.str("stream"), a.str("level").toDoubleOrNull()?.toInt() ?: 50)
            "intent" -> deepLink(a.str("uri"), a.str("package"))
            "shield" -> shield(a.str("mode") == "on")
        }
    }

    private fun policyAccess(): Boolean {
        val nm = activity.getSystemService(NotificationManager::class.java)
        if (nm.isNotificationPolicyAccessGranted) return true
        start(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        notes += "Do Not Disturb needs access"
        return false
    }

    private fun dnd(mode: String) {
        if (!policyAccess()) return
        val nm = activity.getSystemService(NotificationManager::class.java)
        val isOn = nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        val on = when (mode) { "on" -> true; "off" -> false; else -> !isOn }
        nm.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
        notes += if (on) "Do Not Disturb on" else "Do Not Disturb off"
    }

    private fun ringer(mode: String) {
        val audio = activity.getSystemService(AudioManager::class.java)
        val target = when (mode) { "silent" -> AudioManager.RINGER_MODE_SILENT; "vibrate" -> AudioManager.RINGER_MODE_VIBRATE; else -> AudioManager.RINGER_MODE_NORMAL }
        // Leaving or entering silent changes Do Not Disturb state: Android asks for policy access
        val nm = activity.getSystemService(NotificationManager::class.java)
        if (!nm.isNotificationPolicyAccessGranted && (target == AudioManager.RINGER_MODE_SILENT || audio.ringerMode == AudioManager.RINGER_MODE_SILENT)) {
            policyAccess(); return
        }
        audio.ringerMode = target
        notes += "Ring mode set"
    }

    private fun volume(stream: String, level: Int) {
        val audio = activity.getSystemService(AudioManager::class.java)
        val s = when (stream) { "ring" -> AudioManager.STREAM_RING; "alarm" -> AudioManager.STREAM_ALARM; else -> AudioManager.STREAM_MUSIC }
        audio.setStreamVolume(s, Automations.volumeStep(level, audio.getStreamMaxVolume(s)), AudioManager.FLAG_SHOW_UI)
        notes += "Volume $level %"
    }

    private fun deepLink(uri: String, pkg: String) {
        val intent = if (uri.startsWith("intent:", ignoreCase = true)) {
            Intent.parseUri(uri, Intent.URI_INTENT_SCHEME).apply { selector = null }
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse(uri))
        }
        if (pkg.isNotEmpty()) intent.setPackage(pkg)
        start(intent)
        notes += "Sent to another app"
    }

    private fun shield(on: Boolean) {
        val installed = try {
            activity.packageManager.getPackageInfo(Shield.PACKAGE, 0); true
        } catch (e: PackageManager.NameNotFoundException) { false }
        if (!installed) { notes += "Shield is not installed"; return }
        // docs/shield-intent.md: explicit package, and only a receiver holding the signature
        // permission (the real Shield, signed with the same key) gets it
        activity.sendBroadcast(Shield.intent(on, activity.packageName), Shield.PERMISSION)
        notes += if (on) "Shield on" else "Shield off"
    }

    private fun flashlight(mode: String, next: () -> Unit) {
        val cam = activity.getSystemService(CameraManager::class.java)
        val id = cam.cameraIdList.firstOrNull { cam.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        if (id == null) { notes += "No flashlight"; return next() }
        fun set(on: Boolean) {
            try { cam.setTorchMode(id, on); notes += if (on) "Flashlight on" else "Flashlight off" } catch (e: Exception) { notes += "Flashlight busy" }
            next()
        }
        if (mode == "on" || mode == "off") return set(mode == "on")
        // Toggling needs the current state, which only comes through the torch callback: registered
        // for this one answer, then dropped (or given up after 300 ms)
        var answered = false
        val cb = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId != id || answered) return
                answered = true
                cam.unregisterTorchCallback(this)
                set(!enabled)
            }
            override fun onTorchModeUnavailable(cameraId: String) {
                if (cameraId != id || answered) return
                answered = true
                cam.unregisterTorchCallback(this)
                notes += "Flashlight busy"; next()
            }
        }
        cam.registerTorchCallback(cb, main)
        main.postDelayed({
            if (answered) return@postDelayed
            answered = true
            cam.unregisterTorchCallback(cb)
            set(true)
        }, 300)
    }
}

/** The contract with Shield (docs/shield-intent.md). */
object Shield {
    const val PACKAGE = "casa.mignon.shield"
    const val ACTION = "casa.mignon.shield.action.SET_ENABLED"
    const val PERMISSION = "casa.mignon.shield.permission.CONTROL"
    const val EXTRA_ENABLED = "casa.mignon.shield.extra.ENABLED"
    const val EXTRA_SOURCE = "casa.mignon.shield.extra.SOURCE"

    fun intent(on: Boolean, source: String): Intent = Intent(ACTION)
        .setPackage(PACKAGE)
        .putExtra(EXTRA_ENABLED, on)
        .putExtra(EXTRA_SOURCE, source)
        .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
}
