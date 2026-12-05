package casa.mignon.beacon

import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.provider.Settings
import androidx.activity.result.ActivityResult
import androidx.core.content.FileProvider
import casa.mignon.beacon.automation.ActionRunner
import casa.mignon.beacon.automation.Automations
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
 * Disturb access, running actions, backup files, opening links and installing an update.
 *
 * Battery: NFC reader mode is on only while a scan waits (between `scan` and its answer or `cancel`)
 * and only while Beacon is in front; Android turns it off when the activity pauses and it comes back
 * on resume if the scan still waits. Nothing runs in the background.
 */
@CapacitorPlugin(name = "BeaconNfc")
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
        a.enableReaderMode(activity, { tag -> onTag(tag) }, flags, null)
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

    @PluginMethod
    fun permissions(call: PluginCall) {
        val nm = context.getSystemService(NotificationManager::class.java)
        call.resolve(JSObject().put("dnd", nm.isNotificationPolicyAccessGranted))
    }

    @PluginMethod
    fun requestDnd(call: PluginCall) {
        startOutside(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        call.resolve()
    }

    @PluginMethod
    fun run(call: PluginCall) {
        val actions = Automations.parseActions(call.getArray("actions", JSArray()).toString())
        activity.runOnUiThread {
            ActionRunner(activity).run(actions) { notes -> call.resolve(JSObject().put("done", JSArray(notes))) }
        }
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
        if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            startOutside(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
            return call.reject("Allow installs from Beacon, then try again.", "io")
        }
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

private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (out.size() < limit) {
        val n = read(buf, 0, minOf(buf.size, limit - out.size()))
        if (n < 0) break
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}
