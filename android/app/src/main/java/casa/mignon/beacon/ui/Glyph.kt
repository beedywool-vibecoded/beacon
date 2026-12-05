package casa.mignon.beacon.ui

import android.content.Context
import casa.mignon.beacon.R
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.Icon

/** A Material Symbol as a bitmap: notification icons for the step or chore they come from. */
object Glyph {
    @Volatile private var names: Map<String, String>? = null

    /** The ligature of a web icon key (web/src/icons.ts and the kit's, res/raw/icon_names.txt). */
    fun ligature(c: Context, key: String): String {
        val map = names ?: runCatching {
            c.resources.openRawResource(R.raw.icon_names).bufferedReader().readLines()
                .mapNotNull { l -> l.split(' ').takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
        }.getOrDefault(emptyMap()).also { names = it }
        return map[key] ?: key
    }

    fun bitmap(c: Context, key: String, px: Int, color: Int = Color.WHITE, filled: Boolean = true): Bitmap? {
        val tf = Palette.symbols(c) ?: return null
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = tf
            textSize = px.toFloat()
            this.color = color
            textAlign = Paint.Align.CENTER
            fontVariationSettings = if (filled) "'FILL' 1" else "'FILL' 0"
        }
        val fm = p.fontMetrics
        Canvas(b).drawText(ligature(c, key), px / 2f, px / 2f - (fm.ascent + fm.descent) / 2f, p)
        return b
    }

    fun icon(c: Context, key: String): Icon? = bitmap(c, key, 96)?.let { Icon.createWithBitmap(it) }
}
