package casa.mignon.beacon.print

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.time.LocalDateTime

/** A page Beacon writes itself (a print action): text already interpolated, nothing left to fill in. */
data class PageSpec(
    val title: String,
    val body: String,
    val items: List<String>,
    val qr: String,
    val dateLine: String,
    val paper: Paper,
)

/** Sizes on the sheet, pure so the tests can check them: 600 dpi pixels. */
object PageGeometry {
    fun mm(v: Double) = Math.round(v / 25.4 * Paper.DPI).toInt()
    fun pt(v: Double) = (v * Paper.DPI / 72).toFloat()

    val MARGIN = mm(15.0)
    val GAP = mm(5.0)
    val QR_MIN = mm(25.0)
    val QR_MAX = mm(70.0)
    const val BAND_ROWS = 1024

    /**
     * Pixels per QR module for `modules` modules (quiet zone included) in at most `room` pixels
     * high and `width` wide: whole pixels, so the modules stay sharp, between QR_MIN and QR_MAX.
     */
    fun qrModule(modules: Int, width: Int, room: Int): Int {
        val side = minOf(width, QR_MAX, maxOf(room, QR_MIN))
        return maxOf(1, side / modules)
    }
}

/**
 * Draws a PageSpec in gray at 600 dpi, band by band (never a whole 35-megapixel bitmap: Android's
 * canvas limits and the phone's memory), straight into an HbplJob.
 * Layout: title, date line, wrapped body, a checklist (an empty box per item), then a big centred
 * QR code. What doesn't fit on the sheet is cut.
 */
object PageRender {
    private const val INK = Color.BLACK

    private fun family(style: Int): Typeface {
        val fallback = Typeface.create(null as String?, style)
        for (name in arrayOf("google-sans-flex", "google-sans")) {
            val t = Typeface.create(name, style)
            if (t != fallback) return t
        }
        return Typeface.create(Typeface.SANS_SERIF, style)
    }

    private fun text(size: Float, bold: Boolean) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = INK
        textSize = size
        typeface = family(if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun layout(s: String, paint: TextPaint, width: Int): StaticLayout =
        StaticLayout.Builder.obtain(s, 0, s.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.15f)
            .build()

    /** Encodes the page as a finished gray job. Call off the main thread. */
    fun encode(spec: PageSpec, jobName: String, now: LocalDateTime): ByteArray {
        val job = HbplJob(color = false, jobName = jobName, user = "Beacon", date = now)
        addTo(job, spec)
        return job.finish()
    }

    /** Adds the page to a job (several pages, or copies with job.repeatPage). */
    fun addTo(job: HbplJob, spec: PageSpec): Int {
        val g = PageGeometry
        val w = spec.paper.width
        val h = spec.paper.height
        val left = g.MARGIN
        val cw = w - 2 * g.MARGIN

        // Everything placed once; each band draws it again shifted
        val draws = ArrayList<(Canvas) -> Unit>()
        var y = g.MARGIN.toFloat()
        fun block(l: StaticLayout, x: Float) {
            val top = y
            draws += { c -> c.save(); c.translate(x, top); l.draw(c); c.restore() }
            y += l.height
        }
        if (spec.title.isNotBlank()) block(layout(spec.title.trim(), text(g.pt(26.0), true), cw), left.toFloat())
        if (spec.dateLine.isNotBlank()) { y += g.mm(1.5); block(layout(spec.dateLine.trim(), text(g.pt(11.0), false), cw), left.toFloat()) }
        if (spec.body.isNotBlank()) { y += g.GAP; block(layout(spec.body.trim(), text(g.pt(13.0), false), cw), left.toFloat()) }
        val items = spec.items.map { it.trim() }.filter { it.isNotEmpty() }
        if (items.isNotEmpty()) {
            y += g.GAP
            val paint = text(g.pt(13.0), false)
            val box = g.pt(11.0)
            val stroke = g.pt(1.2)
            val indent = box + g.mm(3.0)
            val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; style = Paint.Style.STROKE; strokeWidth = stroke }
            for (item in items) {
                y += g.mm(1.5)
                val l = layout(item, paint, (cw - indent).toInt())
                // The box sits on the first line, centred on its x-height band
                val boxTop = y + l.getLineBaseline(0) - box + stroke / 2
                draws += { c -> c.drawRect(left + stroke / 2, boxTop, left + box - stroke / 2, boxTop + box - stroke, boxPaint) }
                block(l, left + indent)
            }
        }
        val qr = spec.qr.trim()
        if (qr.isNotEmpty()) {
            y += g.GAP * 2
            val m = qrMatrix(qr)
            val n = m.width + 8 // a 4-module quiet zone each side, white paper
            val px = g.qrModule(n, cw, (h - g.MARGIN - y).toInt())
            val x0 = (w - n * px) / 2 + 4 * px
            val y0 = y.toInt() + 4 * px
            val fill = Paint().apply { color = INK; style = Paint.Style.FILL } // no anti-aliasing: whole-pixel modules
            draws += { c ->
                for (my in 0 until m.height) {
                    var mx = 0
                    while (mx < m.width) {
                        if (!m[mx, my]) { mx++; continue }
                        val start = mx
                        while (mx < m.width && m[mx, my]) mx++
                        c.drawRect((x0 + start * px).toFloat(), (y0 + my * px).toFloat(), (x0 + mx * px).toFloat(), (y0 + (my + 1) * px).toFloat(), fill)
                    }
                }
            }
        }

        val band = Bitmap.createBitmap(w, minOf(g.BAND_ROWS, h), Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(band)
            var bandTop = -1
            return job.addPage(w, h) { row, out ->
                if (bandTop < 0 || row >= bandTop + band.height) {
                    bandTop = row
                    band.eraseColor(Color.WHITE)
                    canvas.save()
                    canvas.translate(0f, -bandTop.toFloat())
                    for (d in draws) d(canvas)
                    canvas.restore()
                }
                band.getPixels(out, 0, w, 0, row - bandTop, w, 1)
            }
        } finally {
            band.recycle()
        }
    }

    private fun qrMatrix(s: String): BitMatrix = try {
        QRCodeWriter().encode(
            s, BarcodeFormat.QR_CODE, 0, 0,
            mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.CHARACTER_SET to "UTF-8", EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M),
        )
    } catch (e: WriterException) {
        throw IllegalArgumentException("This text is too long for a QR code.", e)
    }
}
