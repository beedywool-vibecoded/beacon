package casa.mignon.beacon.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import casa.mignon.beacon.R
import casa.mignon.beacon.Store

/**
 * The kit's color roles for native screens (the popup card), so they look like the app: the web side
 * copies its computed CSS roles into Preferences ("beacon.theme", per light and dark: web/src/lib/
 * themeSync.ts) whenever the theme changes; before Beacon was ever opened, the kit's baseline purple.
 */
class Palette(
    val surface: Int,
    val sch: Int,
    val schh: Int,
    val onSurface: Int,
    val onSv: Int,
    val primary: Int,
    val onPrimary: Int,
    val secc: Int,
    val onSecc: Int,
    val pc: Int,
    val onPc: Int,
    val outlineV: Int,
    /** Tertiary container: one of the drifting shapes on the ringing screen */
    val tc: Int,
    val dark: Boolean,
) {
    companion object {
        // The kit's styles.css baseline (seed #6750A4, tonal spot)
        private val LIGHT = mapOf(
            "surface" to "#fef7ff", "sch" to "#ece6f0", "schh" to "#e6e0e9", "on-surface" to "#1d1b20", "on-sv" to "#49454f",
            "primary" to "#65558f", "on-primary" to "#ffffff", "secc" to "#e8def8", "on-secc" to "#4a4458",
            "pc" to "#eaddff", "on-pc" to "#4f378b", "outline-v" to "#cac4d0", "tc" to "#ffd8e4",
        )
        private val DARK = mapOf(
            "surface" to "#141218", "sch" to "#2b2930", "schh" to "#36343b", "on-surface" to "#e6e0e9", "on-sv" to "#cac4d0",
            "primary" to "#d0bcff", "on-primary" to "#381e72", "secc" to "#4a4458", "on-secc" to "#e8def8",
            "pc" to "#4f378b", "on-pc" to "#eaddff", "outline-v" to "#49454f", "tc" to "#633b48",
        )

        fun isDark(c: Context) = (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

        fun of(c: Context): Palette {
            val dark = isDark(c)
            val saved = Store.json(c, Store.THEME).optJSONObject(if (dark) "dark" else "light")
            val base = if (dark) DARK else LIGHT
            fun col(k: String): Int = try { Color.parseColor(saved?.optString(k)?.takeIf { it.startsWith("#") } ?: base[k]!!) } catch (e: Exception) { Color.parseColor(base[k]!!) }
            return Palette(
                col("surface"), col("sch"), col("schh"), col("on-surface"), col("on-sv"), col("primary"), col("on-primary"),
                col("secc"), col("on-secc"), col("pc"), col("on-pc"), col("outline-v"), col("tc"), dark,
            )
        }

        /** Google Sans Flex where the phone has it (Pixels), else Google Sans, else the system's. */
        fun font(weight: Int = 400): Typeface {
            // Android 8 has no weight API: bold from 600, else regular
            fun weighted(t: Typeface) = if (android.os.Build.VERSION.SDK_INT >= 28) Typeface.create(t, weight, false)
            else Typeface.create(t, if (weight >= 600) Typeface.BOLD else Typeface.NORMAL)
            for (f in listOf("google-sans-flex", "google-sans", "google-sans-text")) {
                val t = Typeface.create(f, Typeface.NORMAL)
                if (t != Typeface.DEFAULT) return weighted(t)
            }
            return weighted(Typeface.SANS_SERIF)
        }

        /** The Material Symbols subset (tools/native-icons.sh): ligature names draw their glyph. */
        fun symbols(c: Context): Typeface? = try { ResourcesCompat.getFont(c, R.font.material_symbols) } catch (e: Exception) { null }
    }
}
