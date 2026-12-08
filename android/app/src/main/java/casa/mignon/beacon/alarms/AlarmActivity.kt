package casa.mignon.beacon.alarms

import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.InputFilter
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.core.view.WindowCompat
import casa.mignon.beacon.AutomationActivity
import casa.mignon.beacon.nfc.Hex
import casa.mignon.beacon.nfc.Records
import casa.mignon.beacon.ui.DriftShapesView
import casa.mignon.beacon.ui.Ease
import casa.mignon.beacon.ui.Glyph
import casa.mignon.beacon.ui.KitFont
import casa.mignon.beacon.ui.KitShape
import casa.mignon.beacon.ui.MorphShapeView
import casa.mignon.beacon.ui.Palette
import java.time.ZoneId

/**
 * The ringing alarm, full screen over the lock screen (it turns the screen on), in Shield's block
 * screen look: the kit's shapes drifting behind, and in the middle a shape slowly morphing from
 * cookie to sunny and back around the alarm glyph; the time, big; the alarm's name; "Scan <tag> to
 * stop."; Snooze (once); "Lost the tag?" (type the code shown); Stop once it has rung 10 minutes.
 *
 * Only the alarm's tag stops it: NFC reader mode is on while this screen is in front (any other tag
 * says "Not this tag." and does nothing). Locked with "Require device unlock for NFC" on, Android
 * reads no tag: the screen asks for the unlock once (then on a tap on the scan line) and stays in
 * front after it. With the screen elsewhere, the tag still stops it through
 * AutomationActivity if it carries Beacon's record. Native and light (no WebView); one animator,
 * only while it shows. Back does nothing: the alarm rings until it's stopped.
 */
class AlarmActivity : ComponentActivity() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var pal: Palette
    private lateinit var drift: DriftShapesView
    private lateinit var shape: MorphShapeView
    private lateinit var col: LinearLayout
    private lateinit var clock: TextView
    private lateinit var name: TextView
    private lateinit var scan: TextView
    private lateinit var note: TextView
    private lateinit var snooze: Button
    private lateinit var stop: Button
    private var panel: View? = null
    private var anim: ValueAnimator? = null
    private var started = 0L
    private var alarm: Alarm? = null

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)
    private fun dpi(v: Float) = dp(v).toInt()

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            main.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overLockScreen()
        pal = Palette.of(this)
        window.setBackgroundDrawable(ColorDrawable(pal.surface))
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !pal.dark
            isAppearanceLightNavigationBars = !pal.dark
        }
        if (Build.VERSION.SDK_INT >= 29) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        build()
        // Back does nothing: only the tag (or the code, or Stop after 10 minutes) ends it
        onBackPressedDispatcher.addCallback(this) {}
        if (Alarms.state(this).ringing == null) return finish()
        // Opened by the fallback notification (Android refused the service from the background): an
        // activity in front may start it, and the alarm's own sound takes over from the channel's
        AlarmService.ensure(this)
    }

    @Suppress("DEPRECATION")
    private fun overLockScreen() {
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun build() {
        drift = DriftShapesView(this).apply { setColors(pal.pc, pal.secc, pal.tc, pal.dark) }
        shape = MorphShapeView(this).apply {
            from = KitShape.COOKIE
            to = KitShape.SUNNY
            symbolFace = Palette.symbols(context)
            symbol = Glyph.ligature(context, "alarm")
            setColors(pal.pc, pal.onPc)
        }
        clock = text(64f, 400, pal.onSurface).apply { fontFeatureSettings = "tnum" }
        name = text(22f, 500, pal.onSurface)
        // Locked with "Require device unlock for NFC" on: a tap here asks to unlock (Android reads no tag till then)
        scan = text(15f, 400, pal.onSv).apply { setOnClickListener { if (needsUnlock()) askUnlock() } }
        note = text(15f, 500, pal.primary).apply { alpha = 0f; text = " " }
        snooze = pill("Snooze 10 min", "snooze", pal.secc, pal.onSecc, big = true).apply { setOnClickListener { snoozeNow() } }
        stop = pill("Stop", "stop", pal.primary, pal.onPrimary, big = true).apply {
            visibility = View.GONE
            setOnClickListener { if (canStopPlain()) stopNow() }
        }
        val lost = pill("Lost the tag?", "tagLost", 0, pal.primary, mid = true).apply { setOnClickListener { showCode() } }

        // The shape's 100-unit box is 152 dp (the view adds room for the lobes)
        val side = (dp(152f) * MorphShapeView.BOX / 100f).toInt()
        col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            clipChildren = false
            setPadding(dpi(24f), 0, dpi(24f), 0)
            addView(shape, LinearLayout.LayoutParams(side, side))
            addView(clock, wrap(20f))
            addView(name, wrap(4f))
            addView(scan, wrap(8f))
            addView(note, wrap(8f))
            // Big buttons for a hand barely awake: the width of the column (at most 360 dp), 96 dp tall
            val bw = bigWidth()
            addView(snooze, LinearLayout.LayoutParams(bw, dpi(96f)).apply { topMargin = dpi(32f) })
            addView(stop, LinearLayout.LayoutParams(bw, dpi(96f)).apply { topMargin = dpi(12f) })
            addView(lost, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dpi(56f)).apply { topMargin = dpi(12f) })
        }
        setContentView(FrameLayout(this).apply {
            clipChildren = false
            addView(drift, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        })
    }

    private fun text(sp: Float, weight: Int, color: Int) = TextView(this).apply {
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        typeface = KitFont.of(context, weight)
        gravity = Gravity.CENTER
        includeFontPadding = false
    }

    private fun wrap(top: Float) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        .apply { topMargin = dpi(top) }

    private fun icon(key: String, color: Int, size: Float = 18f): Drawable? = Glyph.bitmap(this, key, dpi(size), color, filled = false)?.let { BitmapDrawable(resources, it) }

    /**
     * A kit button, full pill (no fill: a text button). Normal: 48 dp tall, 15 sp, an 18 dp icon.
     * [big] (the ringing screen's Snooze and Stop, M3 Expressive's extra-large): 24 sp, a 32 dp icon,
     * centred. [mid]: 18 sp, a 24 dp icon.
     */
    private fun pill(label: String, glyph: String, fill: Int, ink: Int, big: Boolean = false, mid: Boolean = false) = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(ink)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (big) 24f else if (mid) 18f else 15f)
        typeface = KitFont.of(context, 500)
        background = if (fill != 0) GradientDrawable().apply { cornerRadius = dp(if (big) 48f else 24f); setColor(fill) } else null
        stateListAnimator = null
        val size = if (big) 32f else if (mid) 24f else 18f
        val ic = icon(glyph, ink, size)
        val s = dpi(size)
        ic?.setBounds(0, 0, s, s)
        setCompoundDrawables(ic, null, null, null)
        compoundDrawablePadding = dpi(if (big) 12f else 8f)
        if (big) centre(this, s) else setPadding(dpi(if (fill != 0) 20f else 16f), 0, dpi(24f), 0)
    }

    /** The big buttons' width: the column's (24 dp each side), at most 360 dp */
    private fun bigWidth() = minOf(resources.displayMetrics.widthPixels - dpi(48f), dpi(360f))

    /** Icon and words centred together in a big button (a compound icon sits at the padding) */
    private fun centre(b: Button, icon: Int = dpi(32f)) {
        val words = b.paint.measureText(b.text.toString())
        val side = ((bigWidth() - words - icon - dpi(12f)) / 2).toInt().coerceAtLeast(dpi(24f))
        b.setPadding(side, 0, side, 0)
    }

    /**
     * Turned or folded: the screen stays (a rebuilt screen lost its tag reader, so the tag did
     * nothing: the manifest keeps it through these changes), the big buttons fit the new width.
     */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        for (b in listOf(snooze, stop)) {
            b.layoutParams = b.layoutParams.apply { width = bigWidth() }
            centre(b)
        }
    }

    /** The reader once more when the screen gets the focus back (a dialog, the shade, a turn) */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && ringing() != null) readerOn()
    }

    // --- State ------------------------------------------------------------------------------

    private fun ringing(): Ringing? = Alarms.state(this).ringing

    private fun refresh() {
        val r = ringing() ?: return finish()
        if (alarm?.id != r.id) alarm = Alarms.find(this, r.id)
        val a = alarm
        clock.text = AlarmPlan.clock(System.currentTimeMillis(), ZoneId.systemDefault())
        name.text = a?.name.orEmpty()
        name.visibility = if (a?.name.isNullOrEmpty()) View.GONE else View.VISIBLE
        scan.text = if (needsUnlock()) "Unlock, then " + AlarmService.scanLine(a).replaceFirstChar { it.lowercase() } else AlarmService.scanLine(a)
        snooze.visibility = if (AlarmPlan.canSnooze(r)) View.VISIBLE else View.GONE
        if (AlarmPlan.stopAllowed(r, System.currentTimeMillis()) && stop.visibility != View.VISIBLE) {
            stop.alpha = 0f
            stop.visibility = View.VISIBLE
            stop.animate().alpha(1f).setDuration(320).setInterpolator(Ease.DECEL).start()
        }
    }

    private fun canStopPlain(): Boolean = ringing()?.let { AlarmPlan.stopAllowed(it, System.currentTimeMillis()) } == true

    private fun stopNow() {
        AlarmService.stop(this)
        finish()
    }

    private fun snoozeNow() {
        val r = ringing() ?: return finish()
        if (!AlarmPlan.canSnooze(r)) return
        AlarmService.snooze(this)
        val until = AlarmPlan.clock(System.currentTimeMillis() + AlarmPlan.SNOOZE_MS, ZoneId.systemDefault())
        android.widget.Toast.makeText(this, "Snoozed until $until.", android.widget.Toast.LENGTH_SHORT).show()
        finish()
    }

    /** A short line under "Scan … to stop.", gone after 3 s */
    private fun say(line: String) {
        note.text = line
        note.animate().cancel()
        note.alpha = 0f
        note.animate().alpha(1f).setDuration(200).setInterpolator(Ease.DECEL).withEndAction {
            note.animate().alpha(0f).setStartDelay(2600).setDuration(300).start()
        }.start()
    }

    // --- The tag ----------------------------------------------------------------------------

    private val adapter: NfcAdapter? get() = NfcAdapter.getDefaultAdapter(this)

    private fun readerOn() {
        val flags = NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V
        runCatching { adapter?.enableReaderMode(this, { tag -> onTag(tag) }, flags, null) }
    }

    // On the reader's thread
    private fun onTag(tag: Tag) {
        val uid = Hex.of(tag.id ?: ByteArray(0), ":")
        val payload = runCatching {
            android.nfc.tech.Ndef.get(tag)?.cachedNdefMessage?.toByteArray()?.let { bytes ->
                casa.mignon.beacon.nfc.Ndef.parse(bytes).firstNotNullOfOrNull { Records.beaconPayload(it) }
            }
        }.getOrNull()
        runOnUiThread {
            val a = alarm ?: ringing()?.let { Alarms.find(this, it.id) }
            if (a == null || !AlarmPlan.sameTag(a.tagUid, uid)) return@runOnUiThread say("Not this tag.")
            AlarmService.stop(this)
            // The tag's own automation runs too, as if Beacon weren't in front (a morning routine)
            if (payload != null) {
                runCatching {
                    startActivity(
                        Intent(this, AutomationActivity::class.java)
                            .putExtra(AutomationActivity.EXTRA_RUN, "${payload.first}.${payload.second}")
                            .putExtra(AutomationActivity.EXTRA_SOURCE, "tag")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            }
            finish()
        }
    }

    // --- Locked: NFC needs the phone unlocked ------------------------------------------------

    /**
     * "Require device unlock for NFC" (Secure NFC) is on and the phone is locked: Android reads no
     * tag at all, so the tag can't stop the alarm until the phone is unlocked.
     */
    private fun needsUnlock(): Boolean {
        val km = getSystemService(android.app.KeyguardManager::class.java) ?: return false
        if (!km.isKeyguardLocked) return false
        if (Build.VERSION.SDK_INT < 29) return false
        val a = adapter ?: return false
        return runCatching { a.isSecureNfcSupported && a.isSecureNfcEnabled }.getOrDefault(false)
    }

    /** Asked by itself once per screen; after that, a tap on the scan line asks again */
    private var autoAsked = false

    /**
     * Android's unlock (fingerprint, face or PIN) over this screen; unlocked, the screen stays in
     * front with the tag reader on, and the alarm rings on until the tag is scanned.
     */
    private fun askUnlock() {
        val km = getSystemService(android.app.KeyguardManager::class.java) ?: return
        if (Build.VERSION.SDK_INT < 26) return
        km.requestDismissKeyguard(this, object : android.app.KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() {
                refresh()
                readerOn()
            }
            override fun onDismissCancelled() = refresh()
            override fun onDismissError() = refresh()
        })
    }

    // --- Lost the tag: the code -------------------------------------------------------------

    private fun showCode() {
        if (panel != null) return
        val r = ringing() ?: return finish()
        val root = window.decorView.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as FrameLayout
        val scrim = FrameLayout(this).apply {
            setBackgroundColor(0x73000000)
            isClickable = true
            alpha = 0f
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpi(24f), dpi(20f), dpi(24f), dpi(20f))
            background = GradientDrawable().apply { cornerRadius = dp(28f); setColor(pal.sch) }
            elevation = dp(6f)
        }
        // The kit's popups: the icon on the title's line
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val ic = View(context).apply { background = icon("tagLost", pal.onSurface)?.also { d -> d.setBounds(0, 0, dpi(22f), dpi(22f)) } }
            addView(ic, LinearLayout.LayoutParams(dpi(22f), dpi(22f)))
            addView(
                TextView(context).apply {
                    text = "Lost the tag?"
                    setTextColor(pal.onSurface)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                    typeface = KitFont.of(context, 500)
                    includeFontPadding = false
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dpi(12f) },
            )
        }
        val how = TextView(this).apply {
            text = "Type this code to stop the alarm."
            setTextColor(pal.onSv)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = KitFont.of(context, 400)
        }
        val code = TextView(this).apply {
            text = AlarmPlan.codeShown(r.code)
            setTextColor(pal.onSurface)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            typeface = KitFont.of(context, 500)
            letterSpacing = 0.08f
            gravity = Gravity.CENTER
            fontFeatureSettings = "tnum"
            // Not copyable: it has to be typed
            setTextIsSelectable(false)
        }
        val field = EditText(this).apply {
            setHint("Code")
            setHintTextColor(pal.onSv)
            setTextColor(pal.onSurface)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = KitFont.of(context, 500)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            filters = arrayOf(InputFilter.LengthFilter(20))
            imeOptions = EditorInfo.IME_ACTION_DONE
            isSingleLine = true
            // The kit's filled field: 12 12 4 4 corners, one step up from the card
            background = GradientDrawable().apply {
                cornerRadii = floatArrayOf(dp(12f), dp(12f), dp(12f), dp(12f), dp(4f), dp(4f), dp(4f), dp(4f))
                setColor(pal.schh)
            }
            setPadding(dpi(16f), 0, dpi(16f), 0)
        }
        val wrong = TextView(this).apply {
            setTextColor(pal.primary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = KitFont.of(context, 500)
        }
        val acts = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        val cancel = pill("Cancel", "close", 0, pal.primary).apply { setOnClickListener { hideCode() } }
        val ok = pill("Stop", "stop", pal.primary, pal.onPrimary)
        val check = {
            val current = ringing()
            if (current != null && AlarmPlan.codeMatches(field.text.toString(), current.code)) stopNow()
            else wrong.text = "That's not the code."
        }
        ok.setOnClickListener { check() }
        field.setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_DONE) { check(); true } else false }
        acts.addView(cancel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dpi(40f)))
        acts.addView(ok, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dpi(40f)).apply { marginStart = dpi(8f) })

        card.addView(head)
        card.addView(how, wrap(16f).apply { width = ViewGroup.LayoutParams.MATCH_PARENT })
        card.addView(code, wrap(16f).apply { width = ViewGroup.LayoutParams.MATCH_PARENT })
        card.addView(field, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpi(56f)).apply { topMargin = dpi(16f) })
        card.addView(wrong, wrap(6f))
        card.addView(acts, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dpi(12f) })

        // Near the top: the keyboard takes the bottom half
        val w = minOf(resources.displayMetrics.widthPixels - dpi(24f), dpi(420f))
        scrim.addView(card, FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dpi(72f) })
        root.addView(scrim, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        panel = scrim
        card.scaleX = 0.94f
        card.scaleY = 0.94f
        scrim.animate().alpha(1f).setDuration(300).setInterpolator(Ease.DECEL).start()
        card.animate().scaleX(1f).scaleY(1f).setDuration(300).setInterpolator(Ease.DECEL).start()
        field.requestFocus()
        main.postDelayed({ getSystemService(InputMethodManager::class.java)?.showSoftInput(field, 0) }, 150)
        onBackPressedDispatcher.addCallback(this) { hideCode(); isEnabled = false }
    }

    private fun hideCode() {
        val p = panel ?: return
        panel = null
        currentFocus?.let { getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(it.windowToken, 0) }
        p.animate().alpha(0f).setDuration(180).setInterpolator(Ease.STANDARD).withEndAction { (p.parent as? ViewGroup)?.removeView(p) }.start()
    }

    // --- Life -------------------------------------------------------------------------------

    override fun onResume() {
        super.onResume()
        AlarmService.onChange = { if (ringing() == null) finish() else refresh() }
        if (ringing() == null) return finish()
        AlarmService.ensure(this)
        // On screen: the ringing notification leaves for the shade (no pop-up over this screen)
        AlarmService.screenShown()
        refresh()
        main.removeCallbacks(tick)
        main.postDelayed(tick, 1000)
        readerOn()
        if (needsUnlock() && !autoAsked) {
            autoAsked = true
            main.postDelayed({ if (!isFinishing && needsUnlock()) askUnlock() }, 600)
        }
        if (reducedMotion()) still() else play()
    }

    override fun onPause() {
        super.onPause()
        runCatching { adapter?.disableReaderMode(this) }
        main.removeCallbacks(tick)
        anim?.cancel()
        AlarmService.onChange = null
    }

    private fun reducedMotion() = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    private fun still() {
        drift.reveal.fill(1f)
        drift.time = 0f
        shape.progress = 0f
        col.alpha = 1f
    }

    /** One animator: the content arrives, then the shape morphs slowly back and forth and turns, the drift moves on */
    private fun play() {
        anim?.cancel()
        if (started == 0L) started = SystemClock.uptimeMillis()
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = MORPH_MS
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { frame(SystemClock.uptimeMillis() - started) }
            start()
        }
    }

    private fun frame(ms: Long) {
        val m = ms.toFloat()
        val arrive = Ease.DECEL.getInterpolation((m / 500f).coerceIn(0f, 1f))
        col.alpha = arrive
        col.translationY = (1f - arrive) * dp(24f)
        for (i in 0 until drift.count) drift.reveal[i] = Ease.DECEL.getInterpolation(((m - 120f * i) / 900f).coerceIn(0f, 1f))
        drift.time = m
        val phase = (ms % MORPH_MS).toFloat() / MORPH_MS
        val p = if (phase < 0.5f) Ease.STANDARD.getInterpolation(phase * 2f) else 1f - Ease.STANDARD.getInterpolation((phase - 0.5f) * 2f)
        shape.progress = p
        val sc = 0.92f + 0.08f * p
        shape.scaleX = sc
        shape.scaleY = sc
        shape.turn = m / 1000f * TURN_PER_S
    }

    companion object {
        /** Cookie to sunny and back: 6 s */
        private const val MORPH_MS = 6000L
        private const val TURN_PER_S = 8f
    }
}
