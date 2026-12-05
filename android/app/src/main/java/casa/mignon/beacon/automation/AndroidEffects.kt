package casa.mignon.beacon.automation

import android.Manifest
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.telephony.SmsManager
import android.util.Base64
import android.view.KeyEvent
import android.widget.Toast
import casa.mignon.beacon.Store
import casa.mignon.beacon.chores.Chores
import casa.mignon.beacon.lights.BleLight
import casa.mignon.beacon.lights.Elk
import casa.mignon.beacon.ui.Notifier
import casa.mignon.beacon.ui.PopupActivity
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Every step that isn't logic, done on the phone. Runs on the engine's thread (blocking calls such as
 * Bluetooth, a web request or speech are fine here); what must happen on the main thread is posted
 * there. `foreground`: an activity of Beacon is in front (a tag, Try it now), so Android lets steps
 * open apps and pages; after a long wait it isn't, and those steps post a notification to tap instead.
 */
class AndroidEffects(private val c: Context, private val foreground: Boolean) : Effects {
    private val main = Handler(Looper.getMainLooper())

    override fun sleep(ms: Long) = Thread.sleep(ms)

    override fun perform(step: Step, ctx: RunContext): Outcome {
        val t = ctx::text
        return when (step.type) {
            "dnd" -> dnd(step.str("mode", "on"))
            "ringer" -> ringer(step.str("mode", "normal"))
            "volume" -> volume(step.str("stream", "media"), step.int("level", 50))
            "flashlight" -> flashlight(step.str("mode", "toggle"))
            "brightness" -> brightness(step.str("mode", "level"), step.int("level", 50))
            "screen_timeout" -> systemSetting(Settings.System.SCREEN_OFF_TIMEOUT, step.int("seconds", 60).coerceIn(10, 3600) * 1000, "Screen timeout set")
            "rotate" -> rotate(step.str("mode", "toggle"))
            "vibrate" -> vibrate(step.str("pattern", "200"))
            "clipboard" -> clipboard(t(step.str("text")))
            "call" -> call(t(step.str("number")), step.bool("direct"))
            "sms" -> sms(t(step.str("number")), t(step.str("text")), step.bool("direct"))
            "alarm" -> start(
                Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, step.int("hour", 7).coerceIn(0, 23))
                    .putExtra(AlarmClock.EXTRA_MINUTES, step.int("minute").coerceIn(0, 59)).putExtra(AlarmClock.EXTRA_MESSAGE, t(step.str("text")))
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true),
                "Set the alarm",
            )
            "timer" -> start(
                Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, step.int("seconds", 300).coerceIn(1, 86400))
                    .putExtra(AlarmClock.EXTRA_MESSAGE, t(step.str("text"))).putExtra(AlarmClock.EXTRA_SKIP_UI, true),
                "Start the timer",
            )
            "camera" -> start(Intent(if (step.str("mode") == "video") MediaStore.INTENT_ACTION_VIDEO_CAMERA else MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Open the camera")
            "panel" -> panel(step.str("panel", "wifi"))
            "settings" -> start(settingsPage(step.str("page", "main")), "Open settings")
            "media" -> media(step.str("mode", "play_pause"))
            "speak" -> speak(t(step.str("text")))
            "navigate" -> navigate(t(step.str("address")), step.str("mode", "drive"))
            "open_app" -> openApp(step.str("package"), step.str("label"))
            "shortcut" -> shortcut(step.str("shortcut"), step.str("label"))
            "pwa", "open_url" -> openUrl(t(step.str("url")), step.str("package"))
            "tasker" -> tasker(t(step.str("name")))
            "macrodroid" -> macrodroid(step.str("action", "casa.mignon.beacon.MACRO"), t(step.str("name")))
            "shield" -> if (step.str("mode") == "mode") shieldMode(step.str("modeId").ifEmpty { step.str("label") }, step.str("state", "on"), step.str("label"))
            else shield(step.str("mode", "on"), step.int("minutes", 5))
            "http" -> http(step, ctx)
            "intent" -> intent(step, t)
            "notify" -> notify(step, t)
            "popup" -> popup(t(step.str("title")), t(step.str("text")), step.int("seconds"), step.bool("copy", true))
            "toast" -> toast(t(step.str("text")))
            "read_tag" -> readTag(ctx, step.bool("copy", true))
            "chore_done" -> if (Chores.markDone(c, step.str("chore"))) Outcome.OK else Outcome.fail("Chore not found")
            "lights" -> lights(step)
            else -> Outcome.GONE
        }
    }

    // --- Helpers -----------------------------------------------------------------------------

    private fun <T> onMain(block: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) return block()
        var out: Result<T>? = null
        val latch = CountDownLatch(1)
        main.post { out = runCatching(block); latch.countDown() }
        latch.await(5, TimeUnit.SECONDS)
        return out?.getOrThrow() ?: throw IllegalStateException("Timed out")
    }

    private fun granted(p: String) = c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    /** Opens something: straight away with Beacon in front, else a notification to tap. */
    private fun start(intent: Intent, what: String): Outcome {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (!foreground) {
            if (intent.resolveActivity(c.packageManager) == null) return Outcome.fail("Nothing opens it")
            Notifier.tapToOpen(c, what, intent)
            return Outcome(true, "Tap the notification")
        }
        return try {
            onMain { c.startActivity(intent) }
            Outcome.OK
        } catch (e: ActivityNotFoundException) {
            Outcome.fail("Nothing opens it")
        }
    }

    private fun policy(): Boolean = c.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted

    // --- Phone -------------------------------------------------------------------------------

    private fun dnd(mode: String): Outcome {
        if (!policy()) return Outcome.fail("Needs Do Not Disturb access")
        val nm = c.getSystemService(NotificationManager::class.java)
        val isOn = nm.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL
        val on = when (mode) { "on" -> true; "off" -> false; else -> !isOn }
        nm.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
        return Outcome(true, if (on) "On" else "Off")
    }

    private fun ringer(mode: String): Outcome {
        val audio = c.getSystemService(AudioManager::class.java)
        val target = when (mode) { "silent" -> AudioManager.RINGER_MODE_SILENT; "vibrate" -> AudioManager.RINGER_MODE_VIBRATE; else -> AudioManager.RINGER_MODE_NORMAL }
        // Entering or leaving silent changes Do Not Disturb: Android wants policy access for it
        if (!policy() && (target == AudioManager.RINGER_MODE_SILENT || audio.ringerMode == AudioManager.RINGER_MODE_SILENT)) {
            return Outcome.fail("Needs Do Not Disturb access")
        }
        audio.ringerMode = target
        return Outcome.OK
    }

    private fun volume(stream: String, level: Int): Outcome {
        val audio = c.getSystemService(AudioManager::class.java)
        val s = when (stream) {
            "ring" -> AudioManager.STREAM_RING
            "alarm" -> AudioManager.STREAM_ALARM
            "notification" -> AudioManager.STREAM_NOTIFICATION
            "call" -> AudioManager.STREAM_VOICE_CALL
            else -> AudioManager.STREAM_MUSIC
        }
        if ((s == AudioManager.STREAM_RING || s == AudioManager.STREAM_NOTIFICATION) && level == 0 && !policy()) {
            return Outcome.fail("Needs Do Not Disturb access")
        }
        audio.setStreamVolume(s, Steps.volumeStep(level, audio.getStreamMaxVolume(s)), if (foreground) AudioManager.FLAG_SHOW_UI else 0)
        return Outcome(true, "$level %")
    }

    private fun flashlight(mode: String): Outcome {
        val cam = c.getSystemService(CameraManager::class.java)
        val id = cam.cameraIdList.firstOrNull { cam.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            ?: return Outcome.fail("No flashlight")
        val on = when (mode) {
            "on" -> true
            "off" -> false
            else -> !(torchState(cam, id) ?: false)
        }
        return try {
            cam.setTorchMode(id, on)
            Outcome(true, if (on) "On" else "Off")
        } catch (e: Exception) {
            Outcome.fail("Flashlight busy")
        }
    }

    /** The torch's state only comes through its callback: registered for one answer, at most 300 ms. */
    private fun torchState(cam: CameraManager, id: String): Boolean? {
        val thread = HandlerThread("torch").apply { start() }
        var state: Boolean? = null
        val latch = CountDownLatch(1)
        val cb = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId == id) { state = enabled; latch.countDown() }
            }
        }
        cam.registerTorchCallback(cb, Handler(thread.looper))
        latch.await(300, TimeUnit.MILLISECONDS)
        cam.unregisterTorchCallback(cb)
        thread.quitSafely()
        return state
    }

    private fun systemSetting(name: String, value: Int, note: String): Outcome {
        if (!Settings.System.canWrite(c)) return Outcome.fail("Needs Modify system settings")
        Settings.System.putInt(c.contentResolver, name, value)
        return Outcome(true, note)
    }

    private fun brightness(mode: String, level: Int): Outcome {
        if (!Settings.System.canWrite(c)) return Outcome.fail("Needs Modify system settings")
        val r = c.contentResolver
        if (mode == "auto") {
            Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
            return Outcome(true, "Automatic")
        }
        Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS, Math.round(level.coerceIn(1, 100) * 2.55f).coerceIn(1, 255))
        return Outcome(true, "$level %")
    }

    private fun rotate(mode: String): Outcome {
        if (!Settings.System.canWrite(c)) return Outcome.fail("Needs Modify system settings")
        val cur = Settings.System.getInt(c.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
        val on = when (mode) { "on" -> true; "off" -> false; else -> !cur }
        Settings.System.putInt(c.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (on) 1 else 0)
        return Outcome(true, if (on) "On" else "Off")
    }

    private fun vibrate(pattern: String): Outcome {
        val ms = pattern.split(',', ' ', ';').mapNotNull { it.trim().toLongOrNull()?.coerceIn(0, 5000) }.take(40)
        if (ms.isEmpty()) return Outcome.fail("No pattern")
        val v = if (Build.VERSION.SDK_INT >= 31) c.getSystemService(VibratorManager::class.java).defaultVibrator
        else @Suppress("DEPRECATION") c.getSystemService(Vibrator::class.java)
        // The pattern starts with "on": Android's starts with a pause, so a 0 goes first
        v.vibrate(VibrationEffect.createWaveform((listOf(0L) + ms).toLongArray(), -1))
        return Outcome.OK
    }

    private fun clipboard(text: String): Outcome {
        onMain { c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Beacon", text)) }
        return Outcome.OK
    }

    private fun call(number: String, direct: Boolean): Outcome {
        if (number.isBlank()) return Outcome.fail("No number")
        val uri = Uri.fromParts("tel", number, null)
        if (direct && granted(Manifest.permission.CALL_PHONE)) return start(Intent(Intent.ACTION_CALL, uri), "Call $number")
        return start(Intent(Intent.ACTION_DIAL, uri), "Call $number").let { if (direct) it.copy(note = "Needs Phone: ready to dial") else it }
    }

    private fun sms(number: String, text: String, direct: Boolean): Outcome {
        if (number.isBlank()) return Outcome.fail("No number")
        if (direct && granted(Manifest.permission.SEND_SMS)) {
            val sm = if (Build.VERSION.SDK_INT >= 31) c.getSystemService(SmsManager::class.java) else @Suppress("DEPRECATION") SmsManager.getDefault()
            sm.sendMultipartTextMessage(number, null, sm.divideMessage(text), null, null)
            return Outcome(true, "Sent")
        }
        val open = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))).putExtra("sms_body", text)
        return start(open, "Text $number").let { if (direct) it.copy(note = "Needs SMS: ready to send") else it }
    }

    private fun panel(p: String): Outcome {
        val intent = when (p) {
            "wifi" -> if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_WIFI) else Intent(Settings.ACTION_WIFI_SETTINGS)
            "internet" -> if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) else Intent(Settings.ACTION_WIRELESS_SETTINGS)
            "nfc" -> if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_NFC) else Intent(Settings.ACTION_NFC_SETTINGS)
            "volume" -> if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_VOLUME) else Intent(Settings.ACTION_SOUND_SETTINGS)
            "bluetooth" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            "location" -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            // No public page for the hotspot: Settings' own tethering page where it exists
            "hotspot" -> Intent().setComponent(ComponentName("com.android.settings", "com.android.settings.TetherSettings"))
                .takeIf { it.resolveActivity(c.packageManager) != null } ?: Intent(Settings.ACTION_WIRELESS_SETTINGS)
            else -> Intent(Settings.ACTION_SETTINGS)
        }
        return start(intent, "Open the settings")
    }

    private fun settingsPage(page: String): Intent = when (page) {
        "display" -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
        "sound" -> Intent(Settings.ACTION_SOUND_SETTINGS)
        "battery" -> Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
        "apps" -> Intent(Settings.ACTION_APPLICATION_SETTINGS)
        "notifications" -> if (Build.VERSION.SDK_INT >= 26) Intent(Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS).takeIf { Build.VERSION.SDK_INT >= 33 } ?: Intent(Settings.ACTION_SETTINGS) else Intent(Settings.ACTION_SETTINGS)
        "wifi" -> Intent(Settings.ACTION_WIFI_SETTINGS)
        "bluetooth" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        "location" -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        "security" -> Intent(Settings.ACTION_SECURITY_SETTINGS)
        "accessibility" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        "date" -> Intent(Settings.ACTION_DATE_SETTINGS)
        "language" -> Intent(Settings.ACTION_LOCALE_SETTINGS)
        "storage" -> Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
        "developer" -> Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        "beacon" -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", c.packageName, null))
        else -> Intent(Settings.ACTION_SETTINGS)
    }

    // --- Media -------------------------------------------------------------------------------

    private fun media(mode: String): Outcome {
        val key = when (mode) {
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        val audio = c.getSystemService(AudioManager::class.java)
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        return Outcome.OK
    }

    /** Says the text and waits until it's said (at most a minute), then lets the voice go. */
    private fun speak(text: String): Outcome {
        if (text.isBlank()) return Outcome.fail("Nothing to say")
        val ready = CountDownLatch(1)
        val done = CountDownLatch(1)
        var status = TextToSpeech.ERROR
        var tts: TextToSpeech? = null
        onMain { tts = TextToSpeech(c.applicationContext) { s -> status = s; ready.countDown() } }
        if (!ready.await(5, TimeUnit.SECONDS) || status != TextToSpeech.SUCCESS) {
            tts?.shutdown()
            return Outcome.fail("No voice on this phone")
        }
        val voice = tts!!
        voice.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) = done.countDown()
            @Deprecated("API < 21") override fun onError(id: String?) = done.countDown()
        })
        voice.speak(text, TextToSpeech.QUEUE_FLUSH, null, "beacon")
        done.await(60, TimeUnit.SECONDS)
        voice.shutdown()
        return Outcome.OK
    }

    private fun navigate(address: String, mode: String): Outcome {
        if (address.isBlank()) return Outcome.fail("No address")
        val travel = when (mode) { "walk" -> "walking"; "transit" -> "transit"; "bike" -> "bicycling"; else -> "driving" }
        val url = "https://www.google.com/maps/dir/?api=1&destination=${Uri.encode(address)}&travelmode=$travel&dir_action=navigate"
        return start(Intent(Intent.ACTION_VIEW, Uri.parse(url)), "Directions to $address")
    }

    // --- Apps --------------------------------------------------------------------------------

    private fun openApp(pkg: String, label: String): Outcome {
        val launch = c.packageManager.getLaunchIntentForPackage(pkg) ?: return Outcome.fail("App not installed")
        return start(launch, "Open ${label.ifEmpty { pkg }}")
    }

    private fun shortcut(uri: String, label: String): Outcome {
        if (uri.isBlank()) return Outcome.fail("No shortcut chosen")
        val intent = try { Intent.parseUri(uri, Intent.URI_INTENT_SCHEME).apply { selector = null } } catch (e: Exception) { return Outcome.fail("Shortcut broken") }
        return start(intent, "Open ${label.ifEmpty { "the shortcut" }}")
    }

    private fun openUrl(url: String, pkg: String): Outcome {
        if (url.isBlank()) return Outcome.fail("No link")
        val intent = if (url.startsWith("intent:", ignoreCase = true)) {
            Intent.parseUri(url, Intent.URI_INTENT_SCHEME).apply { selector = null; component = null }
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse(url))
        }
        if (pkg.isNotEmpty()) intent.setPackage(pkg)
        return start(intent, "Open the link")
    }

    private fun installed(pkg: String) = try { c.packageManager.getPackageInfo(pkg, 0); true } catch (e: PackageManager.NameNotFoundException) { false }

    private fun tasker(task: String): Outcome {
        if (task.isBlank()) return Outcome.fail("No task name")
        if (!installed(TASKER)) return Outcome.fail("Tasker is not installed")
        if (!granted(TASKER_PERMISSION)) return Outcome.fail("Allow Beacon in Tasker first")
        // Tasker's TaskerIntent, written out: its action, version, task name and a unique data URI
        val i = Intent("net.dinglisch.android.tasker.ACTION_TASK")
            .putExtra("version_number", "1.1").putExtra("task_name", task).putExtra("task_priority", 5)
            .setData(Uri.parse("id:" + System.nanoTime()))
        c.sendBroadcast(i)
        return Outcome.OK
    }

    private fun macrodroid(action: String, macro: String): Outcome {
        if (action.isBlank()) return Outcome.fail("No action")
        // MacroDroid has no "run by name": its "Intent received" trigger listens for this action
        c.sendBroadcast(Intent(action).putExtra("macro", macro).putExtra("source", c.packageName))
        return Outcome.OK
    }

    private fun shield(mode: String, minutes: Int): Outcome {
        if (!installed(Shield.PACKAGE)) return Outcome.fail("Shield is not installed")
        // docs/shield-intent.md: explicit package, delivered only to a receiver holding the signature permission
        val i = when (mode) {
            "pause" -> Shield.pause(minutes, c.packageName)
            "off" -> Shield.intent(false, c.packageName)
            else -> Shield.intent(true, c.packageName)
        }
        c.sendBroadcast(i, Shield.PERMISSION)
        return Outcome(true, if (mode == "pause") "Paused $minutes min" else null)
    }

    /** One of Shield's modes on, off or flipped (Shield says itself if strict mode refuses, or the mode is gone) */
    private fun shieldMode(mode: String, state: String, name: String): Outcome {
        if (!installed(Shield.PACKAGE)) return Outcome.fail("Shield is not installed")
        if (mode.isBlank()) return Outcome.fail("No Shield mode chosen")
        c.sendBroadcast(Shield.mode(mode, state, c.packageName), Shield.PERMISSION)
        val what = when (state) { "off" -> "off"; "toggle" -> "switched"; else -> "on" }
        return Outcome(true, "${name.ifEmpty { mode }} $what")
    }

    // --- Web ---------------------------------------------------------------------------------

    private fun http(s: Step, ctx: RunContext): Outcome {
        val url = ctx.text(s.str("url")).trim()
        if (!url.startsWith("http://") && !url.startsWith("https://")) return Outcome.fail("The address starts with https://")
        // Android 17 blocks devices on the home network without its permission: say so instead of a timeout
        if (Build.VERSION.SDK_INT >= 37 && !granted(LOCAL_NETWORK) && isLocalHost(URL(url).host)) return Outcome.fail("Needs access to devices on your network")
        val conn = URL(url).openConnection() as HttpURLConnection
        val timeout = s.int("timeout", 10).coerceIn(1, 60) * 1000
        conn.connectTimeout = timeout
        conn.readTimeout = timeout
        val method = s.str("method", "GET").uppercase()
        conn.requestMethod = if (method == "PATCH") "POST" else method
        if (method == "PATCH") conn.setRequestProperty("X-HTTP-Method-Override", "PATCH")
        conn.setRequestProperty("User-Agent", "Beacon")
        when (s.str("auth")) {
            "basic" -> conn.setRequestProperty("Authorization", "Basic " + Base64.encodeToString("${ctx.text(s.str("user"))}:${ctx.text(s.str("password"))}".toByteArray(), Base64.NO_WRAP))
            "bearer" -> conn.setRequestProperty("Authorization", "Bearer " + ctx.text(s.str("token")))
        }
        s.objects("headers").forEach { h -> h.optString("key").trim().takeIf { it.isNotEmpty() }?.let { conn.setRequestProperty(it, ctx.text(h.optString("value"))) } }
        val body = ctx.text(s.str("body"))
        if (body.isNotEmpty() && method != "GET" && method != "DELETE") {
            conn.doOutput = true
            if (conn.getRequestProperty("Content-Type") == null) {
                conn.setRequestProperty("Content-Type", if (body.trimStart().startsWith("{") || body.trimStart().startsWith("[")) "application/json" else "text/plain; charset=utf-8")
            }
            conn.outputStream.use { it.write(body.toByteArray()) }
        }
        val code = conn.responseCode
        val stream = if (code >= 400) conn.errorStream else conn.inputStream
        // The answer is kept for the next steps ({http.body}, {http.json.…}): at most 256 KB of it
        val text = stream?.use { String(it.readNBytesCompat(256 * 1024)) }.orEmpty()
        conn.disconnect()
        ctx.run["http.status"] = code.toString()
        ctx.run["http.body"] = text
        return if (code in 200..399) Outcome(true, "$code") else Outcome.fail("The server answered $code")
    }

    private fun isLocalHost(host: String): Boolean {
        val h = host.lowercase().trim('[', ']')
        if (h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home.arpa")) return true
        val p = h.split('.').mapNotNull { it.toIntOrNull() }
        if (p.size == 4) return p[0] == 10 || (p[0] == 192 && p[1] == 168) || (p[0] == 172 && p[1] in 16..31) || (p[0] == 169 && p[1] == 254)
        return ':' in h && (h.startsWith("fe80:") || h.startsWith("fd") || h.startsWith("fc"))
    }

    private fun intent(s: Step, fill: (String) -> String): Outcome {
        val spec = try { IntentSpec.from(s, fill) } catch (e: IllegalArgumentException) { return Outcome.fail(e.message ?: "Incomplete") }
        val i = Intent()
        spec.action?.let { i.action = it }
        when {
            spec.data != null && spec.mime != null -> i.setDataAndType(Uri.parse(spec.data), spec.mime)
            spec.data != null -> i.data = Uri.parse(spec.data)
            spec.mime != null -> i.type = spec.mime
        }
        spec.pkg?.let { i.setPackage(it) }
        spec.component?.let { i.component = ComponentName(it.first, it.second) }
        spec.categories.forEach { i.addCategory(it) }
        for (e in spec.extras) when (val v = e.value) {
            is Int -> i.putExtra(e.key, v)
            is Long -> i.putExtra(e.key, v)
            is Float -> i.putExtra(e.key, v)
            is Boolean -> i.putExtra(e.key, v)
            else -> if (e.type == "uri") i.putExtra(e.key, Uri.parse(v.toString())) else i.putExtra(e.key, v.toString())
        }
        return when (spec.target) {
            "broadcast" -> { c.sendBroadcast(i); Outcome.OK }
            "service" -> try {
                if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
                Outcome.OK
            } catch (e: IllegalStateException) {
                Outcome.fail("Android refused to start it")
            }
            else -> start(i, "Open")
        }
    }

    // --- Show --------------------------------------------------------------------------------

    private fun notify(s: Step, fill: (String) -> String): Outcome {
        if (!Notifier.allowed(c)) return Outcome.fail("Notifications are off for Beacon")
        val list = Steps.parseAll(Store.get(c, Steps.KEY))
        val buttons = s.objects("buttons").mapNotNull { b ->
            val a = list.firstOrNull { it.id == b.optString("automation") } ?: return@mapNotNull null
            b.optString("label").ifBlank { a.name } to "${a.id}.${a.key}"
        }
        Notifier.step(c, (s.id.hashCode() and 0x3fffffff) / 8, fill(s.str("title")), fill(s.str("text")), "bell", buttons)
        return Outcome.OK
    }

    private fun popup(title: String, text: String, seconds: Int, copy: Boolean): Outcome {
        if (!foreground) {
            if (!Notifier.allowed(c)) return Outcome.fail("Notifications are off for Beacon")
            Notifier.step(c, (title + text).hashCode() and 0xffffff, title, text, "popup", emptyList())
            return Outcome(true, "Shown as a notification")
        }
        onMain { PopupActivity.show(c, title, text, seconds.coerceIn(0, 600), copy) }
        return Outcome.OK
    }

    private fun toast(text: String): Outcome {
        if (text.isBlank()) return Outcome.fail("No text")
        onMain { Toast.makeText(c.applicationContext, text, Toast.LENGTH_LONG).show() }
        return Outcome.OK
    }

    private fun readTag(ctx: RunContext, copy: Boolean): Outcome {
        val rows = ctx.run["tag.rows"] ?: return Outcome.fail("Only works from a tag")
        if (!foreground) return Outcome.fail("Only works from a tag")
        onMain { PopupActivity.tag(c, JSONArray(rows), copy) }
        return Outcome.OK
    }

    // --- Lights --------------------------------------------------------------------------

    private fun lights(s: Step): Outcome {
        val strip = Store.json(c, Store.LIGHT)
        val address = strip.optString("address")
        if (address.isEmpty()) return Outcome.fail("Pick your strip in Settings")
        val frames = Elk.framesFor(
            s.str("mode", "on"), s.str("color", "#ffffff"), s.int("level", 100), s.int("white", 50), s.int("effect", 0), s.int("speed", 50),
        )
        return try {
            BleLight.send(c, address, strip.optString("name"), frames)
            Outcome.OK
        } catch (e: BleLight.LightException) {
            Outcome.fail(e.message ?: "The strip did not answer")
        }
    }

    companion object {
        const val TASKER = "net.dinglisch.android.taskerm"
        const val TASKER_PERMISSION = "net.dinglisch.android.tasker.PERMISSION_RUN_TASKS"
        /** Android 17's permission for talking to devices on the home network (a web request to a LAN address) */
        const val LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
    }
}

fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (out.size() < limit) {
        val n = read(buf, 0, minOf(buf.size, limit - out.size()))
        if (n < 0) break
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}
