package casa.mignon.beacon.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import casa.mignon.beacon.AutomationActivity
import org.json.JSONArray

/**
 * A kit-styled card over whatever is on screen, with no WebView: a popup step's message (closes by
 * itself or on a tap, with Copy), "Run this automation?" before an automation that asks first, or
 * what a tag holds (each value with Copy). Colors are the app's own roles (Palette), the shape and
 * type the kit's dialog (28 dp corners, 22 sp title, 40 dp pill buttons).
 */
class PopupActivity : Activity() {
    private lateinit var pal: Palette
    private val main = Handler(Looper.getMainLooper())

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pal = Palette.of(this)
        // The scrim goes under the status and navigation bars too
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
        if (Build.VERSION.SDK_INT >= 29) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        build(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        main.removeCallbacksAndMessages(null)
        build(intent)
    }

    private fun build(i: Intent) {
        val kind = i.getStringExtra(EXTRA_KIND) ?: "show"
        // Nothing to show (a launch without extras, a task brought back after an update): no blank card
        if (kind == "show" && i.getStringExtra(EXTRA_TITLE).isNullOrEmpty() && i.getStringExtra(EXTRA_TEXT).isNullOrEmpty()) {
            finish()
            return
        }
        val root = FrameLayout(this).apply {
            setOnClickListener { if (kind != "confirm") finish() }
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            // The kit's dialog on a phone: 20 dp from the top, 24 dp sides, 20 + 8 dp at the bottom
            setPadding(dp(24f), dp(20f), dp(24f), dp(28f))
            background = GradientDrawable().apply { cornerRadius = dp(28f).toFloat(); setColor(pal.sch) }
            isClickable = true
            elevation = dp(6f).toFloat()
        }
        val w = minOf(resources.displayMetrics.widthPixels - dp(24f), dp(420f))
        root.addView(card, FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        // The head, like the kit's card head: the icon (22 dp) then the title on one line, 12 dp apart
        val title = i.getStringExtra(EXTRA_TITLE).orEmpty()
        val icon = i.getStringExtra(EXTRA_ICON)?.takeIf { it.isNotEmpty() } ?: when (kind) {
            "confirm" -> "bolt"
            "tag" -> "contactless"
            else -> "popup"
        }
        card.addView(head(icon, title.ifEmpty { "Beacon" }))
        val body = i.getStringExtra(EXTRA_TEXT).orEmpty()

        when (kind) {
            "confirm" -> {
                if (body.isNotEmpty()) card.addView(text(body, 15f, 400, pal.onSv), gapTop(16f))
                card.addView(buttons(
                    "Cancel" to { finish() },
                    "Run" to {
                        startActivity(Intent(this, AutomationActivity::class.java)
                            .putExtra(AutomationActivity.EXTRA_RUN, i.getStringExtra(EXTRA_RUN))
                            .putExtra(AutomationActivity.EXTRA_SOURCE, "confirm")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        finish()
                    },
                ), gapTop(16f))
            }
            "tag" -> {
                val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                val rows = try { JSONArray(i.getStringExtra(EXTRA_ROWS) ?: "[]") } catch (e: Exception) { JSONArray() }
                val copy = i.getBooleanExtra(EXTRA_COPY, true)
                for (n in 0 until rows.length()) {
                    val r = rows.optJSONObject(n) ?: continue
                    list.addView(row(r.optString("title"), r.optString("value"), r.optString("icon"), copy, n, rows.length()), gapTop(if (n == 0) 0f else 2f))
                }
                if (rows.length() == 0) list.addView(text("Nothing else is written on this tag.", 15f, 400, pal.onSv))
                card.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16f) })
                card.addView(buttons("Close" to { finish() }), gapTop(16f))
            }
            else -> {
                if (body.isNotEmpty()) card.addView(text(body, 15f, 400, pal.onSurface).apply { setTextIsSelectable(false) }, gapTop(16f))
                val all = listOf(title, body).filter { it.isNotEmpty() }.joinToString("\n")
                val actions = mutableListOf<Pair<String, () -> Unit>>()
                if (i.getBooleanExtra(EXTRA_COPY, false) && all.isNotEmpty()) actions += "Copy" to { copy(all) }
                actions += "Close" to { finish() }
                card.addView(buttons(*actions.toTypedArray()), gapTop(16f))
                val seconds = i.getIntExtra(EXTRA_SECONDS, 0)
                if (seconds > 0) main.postDelayed({ finish() }, seconds * 1000L)
            }
        }
        setContentView(root)
        card.alpha = 0f; card.scaleX = 0.94f; card.scaleY = 0.94f
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(300).setInterpolator(android.view.animation.PathInterpolator(0.05f, 0.7f, 0.1f, 1f)).start()
    }

    private fun gapTop(v: Float) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(v) }

    private fun text(s: String, sp: Float, weight: Int, color: Int) = TextView(this).apply {
        text = s
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        typeface = Palette.font(weight)
        setTextColor(color)
        setLineSpacing(0f, 1.2f)
    }

    private fun symbol(name: String, size: Float, color: Int) = TextView(this).apply {
        text = Glyph.ligature(this@PopupActivity, name)
        Palette.symbols(this@PopupActivity)?.let { typeface = it }
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, size)
        includeFontPadding = false
        setTextColor(color)
        gravity = Gravity.CENTER
    }

    private fun head(icon: String, title: String) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(symbol(icon, 22f, pal.onSurface), LinearLayout.LayoutParams(dp(22f), dp(22f)))
        addView(text(title, 22f, 500, pal.onSurface), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12f) })
    }

    private fun pill(label: String, filled: Boolean, run: () -> Unit) = TextView(this).apply {
        text = label
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Palette.font(600)
        setTextColor(if (filled) pal.onPrimary else pal.primary)
        gravity = Gravity.CENTER
        minWidth = dp(64f)
        setPadding(dp(if (filled) 24f else 12f), 0, dp(if (filled) 24f else 12f), 0)
        val shape = GradientDrawable().apply { cornerRadius = dp(20f).toFloat(); setColor(if (filled) pal.primary else Color.TRANSPARENT) }
        val mask = GradientDrawable().apply { cornerRadius = dp(20f).toFloat(); setColor(Color.WHITE) }
        background = RippleDrawable(ColorStateList.valueOf(Color.argb(31, Color.red(pal.onSurface), Color.green(pal.onSurface), Color.blue(pal.onSurface))), shape, mask)
        setOnClickListener { run() }
    }

    private fun buttons(vararg b: Pair<String, () -> Unit>) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.END
        b.forEachIndexed { n, (label, run) ->
            addView(pill(label, n == b.lastIndex, run), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40f)).apply { if (n > 0) marginStart = dp(8f) })
        }
    }

    /** One value of a tag: linked rows like the app's (20 dp outer corners, 6 dp between, 2 dp apart). */
    private fun row(title: String, value: String, icon: String, copy: Boolean, n: Int, count: Int): View {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16f), dp(10f), dp(8f), dp(10f))
            val big = dp(20f).toFloat(); val small = dp(6f).toFloat()
            val top = if (n == 0) big else small; val bottom = if (n == count - 1) big else small
            background = GradientDrawable().apply {
                cornerRadii = floatArrayOf(top, top, top, top, bottom, bottom, bottom, bottom)
                setColor(pal.schh)
            }
            minimumHeight = dp(56f)
        }
        if (icon.isNotEmpty()) r.addView(symbol(icon, 20f, pal.onSv), LinearLayout.LayoutParams(dp(20f), dp(20f)).apply { marginEnd = dp(14f) })
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(text(title, 13f, 500, pal.primary))
        col.addView(text(value, 15f, 400, pal.onSurface).apply { maxLines = 6; ellipsize = TextUtils.TruncateAt.END })
        r.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (copy && value.isNotEmpty()) r.addView(pill("Copy", false) { copy(value) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40f)))
        return r
    }

    private fun copy(s: String) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Beacon", s))
        // Android 13+ shows its own "Copied" confirmation
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, "Copied.", Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        const val EXTRA_KIND = "casa.mignon.beacon.popup.KIND"
        const val EXTRA_TITLE = "casa.mignon.beacon.popup.TITLE"
        const val EXTRA_TEXT = "casa.mignon.beacon.popup.TEXT"
        const val EXTRA_ICON = "casa.mignon.beacon.popup.ICON"
        const val EXTRA_SECONDS = "casa.mignon.beacon.popup.SECONDS"
        const val EXTRA_COPY = "casa.mignon.beacon.popup.COPY"
        const val EXTRA_ROWS = "casa.mignon.beacon.popup.ROWS"
        const val EXTRA_RUN = "casa.mignon.beacon.popup.RUN"

        fun show(c: Context, title: String, text: String, seconds: Int, copy: Boolean, icon: String = "") = c.startActivity(
            Intent(c, PopupActivity::class.java).putExtra(EXTRA_KIND, "show").putExtra(EXTRA_TITLE, title).putExtra(EXTRA_TEXT, text)
                .putExtra(EXTRA_SECONDS, seconds).putExtra(EXTRA_COPY, copy).putExtra(EXTRA_ICON, icon).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )

        fun tag(c: Context, rows: JSONArray, copy: Boolean) = c.startActivity(
            Intent(c, PopupActivity::class.java).putExtra(EXTRA_KIND, "tag").putExtra(EXTRA_TITLE, "On this tag").putExtra(EXTRA_ICON, "contactless")
                .putExtra(EXTRA_ROWS, rows.toString()).putExtra(EXTRA_COPY, copy).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )

        fun confirm(c: Context, name: String, icon: String, payload: String) = c.startActivity(
            Intent(c, PopupActivity::class.java).putExtra(EXTRA_KIND, "confirm").putExtra(EXTRA_TITLE, name).putExtra(EXTRA_ICON, icon)
                .putExtra(EXTRA_TEXT, "Run this automation?").putExtra(EXTRA_RUN, payload).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
