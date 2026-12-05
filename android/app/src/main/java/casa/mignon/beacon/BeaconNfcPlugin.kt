package casa.mignon.beacon

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.provider.Settings
import androidx.activity.result.ActivityResult
import androidx.core.content.FileProvider
import android.Manifest
import android.app.AlarmManager
import android.os.Build
import casa.mignon.beacon.automation.AndroidEffects
import casa.mignon.beacon.automation.Runner
import casa.mignon.beacon.automation.Shield
import casa.mignon.beacon.automation.Steps
import casa.mignon.beacon.automation.readNBytesCompat
import casa.mignon.beacon.alarms.AlarmService
import casa.mignon.beacon.alarms.Alarms
import casa.mignon.beacon.chores.Chores
import android.media.RingtoneManager
import casa.mignon.beacon.lights.BleLight
import com.getcapacitor.PermissionState
import com.getcapacitor.annotation.Permission
import com.getcapacitor.annotation.PermissionCallback
import casa.mignon.beacon.nfc.Op
import casa.mignon.beacon.nfc.ScanError
import casa.mignon.beacon.nfc.TagInfo
import casa.mignon.beacon.nfc.TagOps
import com.getcapacitor.JSArray
import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.ActivityCallback
import com.getcapacitor.annotation.CapacitorPlugin
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * The web side's bridge (web/src/lib/nfc.ts `BeaconNfcPlugin`): NFC scans, the phone's apps, Do Not
 * Disturb access, running actions, chores and alarms, backup files, opening links and installing an update.
 *
 * Battery: NFC reader mode is on only while a scan waits (between `scan` and its answer or `cancel`)
 * and only while Beacon is in front; Android turns it off when the activity pauses and it comes back
 * on resume if the scan still waits. Nothing runs in the background.
 */
@CapacitorPlugin(
    name = "BeaconNfc",
    permissions = [
        Permission(alias = "notifications", strings = [Manifest.permission.POST_NOTIFICATIONS]),
        Permission(alias = "location", strings = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION]),
        Permission(alias = "bluetooth", strings = [Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT]),
        Permission(alias = "localNetwork", strings = [AndroidEffects.LOCAL_NETWORK]),
        Permission(alias = "callPhone", strings = [Manifest.permission.CALL_PHONE]),
        Permission(alias = "sendSms", strings = [Manifest.permission.SEND_SMS]),
    ],
)
class BeaconNfcPlugin : Plugin() {
    private var pending: PluginCall? = null
    private var pendingOp: Op? = null

    private val adapter: NfcAdapter? get() = NfcAdapter.getDefaultAdapter(context)

    @PluginMethod
    fun state(call: PluginCall) {
        val a = adapter
        call.resolve(JSObject().put("supported", a != null).put("enabled", a?.isEnabled == true))
    }

    @PluginMethod
    fun openNfcSettings(call: PluginCall) {
        startOutside(Intent(Settings.ACTION_NFC_SETTINGS))
        call.resolve()
    }

    @PluginMethod
    fun scan(call: PluginCall) {
        val a = adapter ?: return call.reject("This phone has no NFC.", "no_nfc")
        if (!a.isEnabled) return call.reject("NFC is off.", "nfc_off")
        val op = try { parseOp(call) } catch (e: Exception) { return call.reject("Bad request.", "io") }
        // One scan at a time: a new one replaces the old
        pending?.reject("Cancelled.", "cancelled")
        pending = call
        pendingOp = op
        activity.runOnUiThread { enableReader() }
    }

    @PluginMethod
    fun cancel(call: PluginCall) {
        stopReader()
        pending?.reject("Cancelled.", "cancelled")
        pending = null
        pendingOp = null
        call.resolve()
    }

    private fun parseOp(call: PluginCall): Op {
        val records = mutableListOf<Map<String, String>>()
        call.getArray("records", JSArray())?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                records += o.keys().asSequence().associateWith { o.opt(it)?.toString().orEmpty() }
            }
        }
        return Op(
            op = call.getString("op") ?: "read",
            records = records,
            raw = call.getString("raw") ?: "",
            password = call.getString("password"),
            uid = call.getString("uid"),
            notUid = call.getString("notUid"),
        )
    }

    private fun enableReader() {
        val a = adapter ?: return
        if (pending == null) return
        val flags = NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V
        // Throws while the activity isn't resumed: handleOnResume turns it on then
        runCatching { a.enableReaderMode(activity, { tag -> onTag(tag) }, flags, null) }
    }

    private fun stopReader() {
        activity?.runOnUiThread { runCatching { adapter?.disableReaderMode(activity) } }
    }

    // On the reader's binder thread: the tag is worked on here, never on the main thread
    private fun onTag(tag: Tag) {
        val call = pending ?: return
        val op = pendingOp ?: return
        try {
            val info = TagOps.perform(tag, op)
            pending = null
            pendingOp = null
            stopReader()
            call.resolve(JSObject().put("tag", toJs(info)))
        } catch (e: ScanError) {
            // A wrong tag or a tag pulled away early: keep waiting (reader mode stays on), say why
            if (e.code == "wrong_tag" || e.code == "lost") {
                notifyListeners("scanNote", JSObject().put("message", e.message))
                return
            }
            pending = null
            pendingOp = null
            stopReader()
            call.reject(e.message, e.code)
        } catch (e: Exception) {
            notifyListeners("scanNote", JSObject().put("message", "The tag moved away. Hold it still and try again."))
        }
    }

    override fun handleOnResume() {
        super.handleOnResume()
        if (pending != null) enableReader()
        settingsCall?.let { settingsCall = null; it.resolve(currentPermissions()) }
    }

    override fun handleOnPause() {
        super.handleOnPause()
        runCatching { adapter?.disableReaderMode(activity) }
    }

    private fun toJs(t: TagInfo): JSObject {
        val records = JSArray()
        t.records.forEach { r -> records.put(JSObject().put("kind", r.kind).put("fields", JSONObject(r.fields))) }
        return JSObject()
            .put("uid", t.uid)
            .put("techs", JSArray(t.techs))
            .put("type", t.type)
            .put("size", t.size ?: JSONObject.NULL)
            .put("used", t.used ?: JSONObject.NULL)
            .put("ndef", t.ndef)
            .put("writable", t.writable)
            .put("canLock", t.canLock)
            .put("formatable", t.formatable)
            .put("password", t.password)
            .put("protected", t.protected)
            .put("records", records)
            .put("raw", t.raw)
    }

    @PluginMethod
    fun apps(call: PluginCall) {
        val pm = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val list = JSArray()
        pm.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { it.first != context.packageName }
            .distinctBy { it.first }
            .forEach { (pkg, label) -> list.put(JSObject().put("package", pkg).put("label", label)) }
        call.resolve(JSObject().put("apps", list))
    }

    private fun has(p: String) = context.checkSelfPermission(p) == android.content.pm.PackageManager.PERMISSION_GRANTED

    private fun currentPermissions(): JSObject {
        val nm = context.getSystemService(NotificationManager::class.java)
        val am = context.getSystemService(AlarmManager::class.java)
        return JSObject()
            .put("dnd", nm.isNotificationPolicyAccessGranted)
            .put("writeSettings", Settings.System.canWrite(context))
            .put("notifications", nm.areNotificationsEnabled())
            .put("location", has(Manifest.permission.ACCESS_FINE_LOCATION))
            .put("bluetooth", if (Build.VERSION.SDK_INT >= 31) has(Manifest.permission.BLUETOOTH_SCAN) && has(Manifest.permission.BLUETOOTH_CONNECT) else true)
            .put("localNetwork", Build.VERSION.SDK_INT < 37 || has(AndroidEffects.LOCAL_NETWORK))
            .put("callPhone", has(Manifest.permission.CALL_PHONE))
            .put("sendSms", has(Manifest.permission.SEND_SMS))
            .put("exactAlarm", Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
            .put("installApps", context.packageManager.canRequestPackageInstalls())
            .put("fullScreen", Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent())
            .put("overlay", Settings.canDrawOverlays(context))
    }

    /** Shield (the sibling app): installed, and whether Beacon holds the permission to control it. */
    @PluginMethod
    fun shieldStatus(call: PluginCall) {
        val installed = try {
            context.packageManager.getPackageInfo(Shield.PACKAGE, 0); true
        } catch (e: android.content.pm.PackageManager.NameNotFoundException) { false }
        call.resolve(JSObject().put("installed", installed).put("linked", installed && has(Shield.PERMISSION)))
    }

    /**
     * Shield's modes for the "Shield mode" step's picker (docs/shield-intent.md, LIST_MODES): an ordered
     * broadcast Shield answers with a JSON array. `answered` false: Shield missing, older than 0.2.0,
     * or Beacon not allowed (another signing key).
     */
    @PluginMethod
    fun shieldModes(call: PluginCall) {
        val installed = try {
            context.packageManager.getPackageInfo(Shield.PACKAGE, 0); true
        } catch (e: android.content.pm.PackageManager.NameNotFoundException) { false }
        if (!installed) return call.resolve(JSObject().put("installed", false).put("answered", false).put("modes", JSArray()))
        val done = java.util.concurrent.atomic.AtomicBoolean(false)
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val timeout = Runnable { if (done.compareAndSet(false, true)) call.resolve(JSObject().put("installed", true).put("answered", false).put("modes", JSArray())) }
        context.sendOrderedBroadcast(
            Shield.listModes(context.packageName), Shield.PERMISSION,
            object : android.content.BroadcastReceiver() {
                override fun onReceive(c: Context, r: Intent) {
                    if (!done.compareAndSet(false, true)) return
                    main.removeCallbacks(timeout)
                    val ok = resultCode == android.app.Activity.RESULT_OK
                    val modes = if (ok) runCatching { JSArray(resultData ?: "[]") }.getOrDefault(JSArray()) else JSArray()
                    call.resolve(JSObject().put("installed", true).put("answered", ok).put("modes", modes))
                }
            },
            main, android.app.Activity.RESULT_CANCELED, null, null,
        )
        // A stopped or slow Shield: the picker doesn't wait forever
        main.postDelayed(timeout, 4000)
    }

    @PluginMethod
    fun permissions(call: PluginCall) = call.resolve(currentPermissions())

    @PluginMethod
    fun requestDnd(call: PluginCall) {
        startOutside(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        call.resolve()
    }

    /** A call waiting for the person to come back from a settings page (answered on resume). */
    private var settingsCall: PluginCall? = null

    @PluginMethod
    fun request(call: PluginCall) {
        val name = call.getString("name") ?: return call.reject("No permission.", "io")
        val pkg = Uri.fromParts("package", context.packageName, null)
        val page = when (name) {
            "dnd" -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            "writeSettings" -> Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkg)
            "installApps" -> Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkg)
            "exactAlarm" -> if (Build.VERSION.SDK_INT >= 31) Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg) else null
            "overlay" -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg)
            "fullScreen" -> if (Build.VERSION.SDK_INT >= 34) Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg) else null
            // Notifications turned off in Android's settings: no dialog any more, its page instead
            "notifications" -> if (Build.VERSION.SDK_INT < 33 || getPermissionState("notifications") == PermissionState.GRANTED) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            } else null
            else -> null
        }
        if (page != null) {
            settingsCall?.resolve(currentPermissions())
            settingsCall = call
            startOutside(page)
            return
        }
        if (name !in setOf("notifications", "location", "bluetooth", "localNetwork", "callPhone", "sendSms")) return call.resolve(currentPermissions())
        if (getPermissionState(name) == PermissionState.DENIED) {
            // Refused for good: Android shows no dialog any more, so Beacon's page in Settings opens
            settingsCall?.resolve(currentPermissions())
            settingsCall = call
            startOutside(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg))
            return
        }
        requestPermissionForAlias(name, call, "onPermission")
    }

    @PermissionCallback
    private fun onPermission(call: PluginCall) {
        call.resolve(currentPermissions())
        if (call.getString("name") == "notifications") Thread { Chores.sync(context) }.start()
    }

    /** Runs an automation as a tag would, with Beacon in front ("Try it now"); resolves with its log. */
    @PluginMethod
    fun run(call: PluginCall) {
        val a = Steps.parseAutomation(call.getObject("automation")) ?: return call.reject("This automation is incomplete.", "io")
        val turn = if (call.data.has("turn")) call.getInt("turn") else null
        Runner.run(context.applicationContext, a, "try", foreground = true, turn = turn) { done ->
            call.resolve(JSObject().put("run", done.log ?: JSONObject.NULL))
        }
    }

    @PluginMethod
    fun lightsScan(call: PluginCall) {
        BleLight.scan(context, 5000) { list, error ->
            if (list == null) return@scan call.reject(error ?: "Bluetooth is off.", "io")
            val arr = JSArray()
            list.forEach { arr.put(JSObject().put("address", it.address).put("name", it.name).put("rssi", it.rssi)) }
            call.resolve(JSObject().put("devices", arr))
        }
    }

    @PluginMethod
    fun syncChores(call: PluginCall) {
        Thread {
            Chores.sync(context)
            call.resolve()
        }.start()
    }

    @PluginMethod
    fun choreDone(call: PluginCall) {
        val id = call.getString("id") ?: return call.reject("No chore.", "io")
        Thread {
            if (Chores.markDone(context, id)) call.resolve() else call.reject("This chore is gone.", "io")
        }.start()
    }

    /**
     * Alarms changed: the alarm clock is armed again. A ringing alarm rings on whatever changed (only
     * its tag, the code or the 10-minute Stop end it; the Alarms page doesn't let it be changed then).
     */
    @PluginMethod
    fun syncAlarms(call: PluginCall) {
        Thread {
            Alarms.sync(context)
            call.resolve()
        }.start()
    }

    /** The ringing alarm's screen, in front (the Alarms page's "Open the alarm") */
    @PluginMethod
    fun openAlarm(call: PluginCall) {
        if (AlarmService.recover(context)) AlarmService.open(context)
        call.resolve()
    }

    /** The phone's alarm sounds (Android's picker): the chosen one's address and name, or null when cancelled. */
    @PluginMethod
    fun pickRingtone(call: PluginCall) {
        val current = call.getString("uri").orEmpty()
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Settings.System.DEFAULT_ALARM_ALERT_URI)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Alarm sound")
            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, if (current.isEmpty()) Settings.System.DEFAULT_ALARM_ALERT_URI else Uri.parse(current))
        try {
            startActivityForResult(call, intent, "onRingtone")
        } catch (e: Exception) {
            call.reject("This phone has no sound picker.", "io")
        }
    }

    @ActivityCallback
    private fun onRingtone(call: PluginCall?, result: ActivityResult) {
        call ?: return
        @Suppress("DEPRECATION")
        val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        if (result.resultCode != android.app.Activity.RESULT_OK || uri == null) return call.resolve(JSObject().put("uri", JSONObject.NULL))
        if (uri == Settings.System.DEFAULT_ALARM_ALERT_URI) return call.resolve(JSObject().put("uri", "").put("name", ""))
        val name = runCatching { RingtoneManager.getRingtone(context, uri)?.getTitle(context) }.getOrNull().orEmpty()
        call.resolve(JSObject().put("uri", uri.toString()).put("name", name))
    }

    @PluginMethod
    fun shortcutApps(call: PluginCall) {
        val pm = context.packageManager
        val list = JSArray()
        pm.queryIntentActivities(Intent(Intent.ACTION_CREATE_SHORTCUT), 0)
            .sortedBy { it.loadLabel(pm).toString().lowercase() }
            .forEach { r ->
                val label = r.loadLabel(pm).toString()
                val app = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(r.activityInfo.packageName, 0)).toString() }.getOrDefault("")
                list.put(JSObject().put("component", "${r.activityInfo.packageName}/${r.activityInfo.name}").put("label", if (app.isNotEmpty() && app != label) "$app: $label" else label))
            }
        call.resolve(JSObject().put("apps", list))
    }

    @PluginMethod
    fun makeShortcut(call: PluginCall) {
        val comp = call.getString("component")?.split('/') ?: return call.reject("No app.", "io")
        if (comp.size != 2) return call.reject("No app.", "io")
        val intent = Intent(Intent.ACTION_CREATE_SHORTCUT).setClassName(comp[0], comp[1])
        try {
            startActivityForResult(call, intent, "onShortcut")
        } catch (e: Exception) {
            call.reject("This app's shortcuts can't be picked here.", "io")
        }
    }

    @ActivityCallback
    private fun onShortcut(call: PluginCall?, result: ActivityResult) {
        call ?: return
        val data = result.data
        @Suppress("DEPRECATION")
        val target = data?.getParcelableExtra<Intent>(Intent.EXTRA_SHORTCUT_INTENT)
        @Suppress("DEPRECATION")
        val label = data?.getStringExtra(Intent.EXTRA_SHORTCUT_NAME).orEmpty()
        // Newer apps answer with a pin request only a launcher may accept: nothing Beacon can keep
        call.resolve(JSObject().put("shortcut", target?.toUri(Intent.URI_INTENT_SCHEME) ?: JSONObject.NULL).put("label", label))
    }

    /** The page a notification opened Beacon at, once ("/chores"), or null. */
    @PluginMethod
    fun pendingPath(call: PluginCall) {
        val p = MainActivity.pendingPath
        MainActivity.pendingPath = null
        call.resolve(JSObject().put("path", p ?: JSONObject.NULL))
    }

    @PluginMethod
    fun saveFile(call: PluginCall) {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/json")
            .putExtra(Intent.EXTRA_TITLE, call.getString("name") ?: "beacon.json")
        startActivityForResult(call, intent, "onSaved")
    }

    @ActivityCallback
    private fun onSaved(call: PluginCall?, result: ActivityResult) {
        call ?: return
        val uri = result.data?.data ?: return call.resolve(JSObject().put("saved", false))
        try {
            context.contentResolver.openOutputStream(uri, "wt")?.use { it.write((call.getString("text") ?: "").toByteArray()) }
            call.resolve(JSObject().put("saved", true))
        } catch (e: Exception) {
            call.reject("The backup was not saved.", "io")
        }
    }

    @PluginMethod
    fun openFile(call: PluginCall) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "application/octet-stream"))
        startActivityForResult(call, intent, "onOpened")
    }

    @ActivityCallback
    private fun onOpened(call: PluginCall?, result: ActivityResult) {
        call ?: return
        val uri = result.data?.data ?: return call.resolve(JSObject().put("text", JSONObject.NULL))
        try {
            // A backup is small: refuse anything over 5 MB rather than read it whole
            val text = context.contentResolver.openInputStream(uri)?.use { s ->
                val bytes = s.readNBytesCompat(5 * 1024 * 1024 + 1)
                if (bytes.size > 5 * 1024 * 1024) throw IllegalStateException("too big")
                String(bytes)
            }
            call.resolve(JSObject().put("text", text ?: JSONObject.NULL))
        } catch (e: Exception) {
            call.reject("This file could not be read.", "io")
        }
    }

    @PluginMethod
    fun openUrl(call: PluginCall) {
        val url = call.getString("url") ?: return call.reject("No link.", "io")
        if (!url.startsWith("https://")) return call.reject("Only https links open here.", "io")
        startOutside(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        call.resolve()
    }

    /**
     * Downloads the release's APK into the cache and hands it to Android's installer (it asks the
     * person; "Install unknown apps" must be allowed for Beacon once). Only an https URL on GitHub.
     */
    @PluginMethod
    fun installApk(call: PluginCall) {
        val url = call.getString("url") ?: return call.reject("No file.", "io")
        val host = runCatching { URL(url).host }.getOrNull().orEmpty()
        if (!url.startsWith("https://") || !(host == "github.com" || host.endsWith(".githubusercontent.com"))) {
            return call.reject("Updates only come from GitHub.", "io")
        }
        // No canRequestPackageInstalls() check first: Android's installer handles that itself (it asks
        // once, or every time with the newer "Ask always" choice, which reports false here). Sending
        // people to the unknown-sources settings instead left them on a page with nothing to do.
        Thread {
            try {
                val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                val file = File(dir, "beacon.apk")
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.instanceFollowRedirects = true
                conn.connectTimeout = 15_000
                conn.readTimeout = 30_000
                if (conn.responseCode != 200) throw IllegalStateException("HTTP ${conn.responseCode}")
                conn.inputStream.use { input -> file.outputStream().use { input.copyTo(it) } }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val install = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                activity.runOnUiThread { context.startActivity(install) }
                call.resolve()
            } catch (e: Exception) {
                call.reject("The update could not be downloaded.", "io")
            }
        }.start()
    }

    private fun startOutside(intent: Intent) {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
