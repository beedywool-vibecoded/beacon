package casa.mignon.beacon.print

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.IOException
import java.time.LocalDateTime

/** A print problem written for people, shown as is. */
class PrintException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Where content of w × h (any unit) lands on the sheet, like press's layoutPage in fit mode:
 * scaled to fill the sheet minus `margin` px keeping its proportions, centred, and a landscape
 * page turned a quarter turn counter-clockwise (its top along the sheet's left edge, as CUPS does).
 * Pure: no android.*, so the tests check it.
 */
object Fit {
    /** Margin kept around pictures (the outer ~4 mm the printer can't reach); PDF pages fill the sheet. */
    val IMAGE_MARGIN = Math.round(4.2 / 25.4 * Paper.DPI).toInt()

    /** `m` is the canvas matrix [a, b, c, d, e, f]: x' = a·x + c·y + e, y' = b·x + d·y + f. */
    class Placement(val rotated: Boolean, val scale: Double, val m: DoubleArray)

    fun place(w: Double, h: Double, paper: Paper, margin: Int): Placement {
        val rotated = w > h
        val ew = if (rotated) h else w
        val eh = if (rotated) w else h
        val s = minOf((paper.width - 2 * margin) / ew, (paper.height - 2 * margin) / eh)
        val ox = (paper.width - ew * s) / 2
        val oy = (paper.height - eh * s) / 2
        // Rotated: content (x, y) -> sheet (ox + y·s, oy + (w - x)·s)
        val m = if (rotated) doubleArrayOf(0.0, -s, s, 0.0, ox, oy + w * s) else doubleArrayOf(s, 0.0, 0.0, s, ox, oy)
        return Placement(rotated, s, m)
    }
}

/**
 * Encodes a picked file (PDF or picture) into a finished job, once, when the print step is made:
 * the automation later only sends the bytes. Call off the main thread: a page takes seconds.
 * Pages are drawn 1024 rows at a time into one band bitmap, never as a whole 600 dpi sheet.
 */
object FileJob {
    class Options(val color: Boolean, val paper: Paper, val copies: Int = 1)
    class Result(val bytes: ByteArray, val pages: Int)

    private const val BAND_ROWS = 1024
    /** Pictures are decoded at most this long on their long side (≈ 300 dpi on A4): a 48 MP photo would need 190 MB. */
    private const val IMAGE_MAX_SIDE = 4200

    fun encode(context: Context, uri: Uri, mime: String?, opts: Options, jobName: String, now: LocalDateTime): Result {
        val job = HbplJob(opts.color, jobName, "Beacon", now)
        val copies = opts.copies.coerceIn(1, 99)
        try {
            val pages = if (mime == "application/pdf") pdf(context, uri, opts, job) else image(context, uri, opts, job)
            // Collated copies (1 2 3, 1 2 3): the encoded pages again, only their page number changed
            for (c in 1 until copies) for (p in 0 until pages) job.repeatPage(p)
            return Result(job.finish(), pages)
        } catch (e: OutOfMemoryError) {
            throw PrintException(
                if (opts.color) "Not enough memory to print this page. Choose gray." else "Not enough memory to print this page.",
            )
        }
    }

    private fun pdf(context: Context, uri: Uri, opts: Options, job: HbplJob): Int {
        // PdfRenderer needs a seekable file: a provider's pipe goes through a cache copy
        var temp: File? = null
        var fd = try {
            context.contentResolver.openFileDescriptor(uri, "r")
        } catch (e: Exception) { null }
        if (fd != null && fd.statSize < 0) { fd.close(); fd = null }
        if (fd == null) {
            val t = File.createTempFile("print", ".pdf", context.cacheDir).also { temp = it }
            try {
                context.contentResolver.openInputStream(uri)?.use { i -> t.outputStream().use { i.copyTo(it) } }
                    ?: throw PrintException("This file couldn't be opened.")
            } catch (e: IOException) {
                t.delete()
                throw PrintException("This file couldn't be opened.", e)
            }
            fd = ParcelFileDescriptor.open(t, ParcelFileDescriptor.MODE_READ_ONLY)
        }
        try {
            val renderer = try {
                PdfRenderer(fd)
            } catch (e: SecurityException) {
                throw PrintException("This PDF is protected by a password.", e)
            } catch (e: IOException) {
                throw PrintException("This PDF couldn't be read.", e)
            }
            renderer.use { r ->
                if (r.pageCount == 0) throw PrintException("This PDF has no pages.")
                val w = opts.paper.width
                val h = opts.paper.height
                val band = Bitmap.createBitmap(w, BAND_ROWS, Bitmap.Config.ARGB_8888)
                try {
                    for (i in 0 until r.pageCount) {
                        r.openPage(i).use { page ->
                            // Page size in points; PDF pages carry their own margins: fill the sheet
                            val fit = Fit.place(page.width.toDouble(), page.height.toDouble(), opts.paper, 0)
                            drawPage(job, w, h, band) { top ->
                                page.render(band, null, matrix(fit, top), PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                            }
                        }
                    }
                } finally {
                    band.recycle()
                }
                return r.pageCount
            }
        } finally {
            fd.close()
            temp?.delete()
        }
    }

    private fun image(context: Context, uri: Uri, opts: Options, job: HbplJob): Int {
        val bmp = try {
            decode(context, uri)
        } catch (e: IOException) {
            throw PrintException("This picture couldn't be read.", e)
        } ?: throw PrintException("This picture couldn't be read.")
        try {
            val w = opts.paper.width
            val h = opts.paper.height
            val fit = Fit.place(bmp.width.toDouble(), bmp.height.toDouble(), opts.paper, Fit.IMAGE_MARGIN)
            val band = Bitmap.createBitmap(w, BAND_ROWS, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(band)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            try {
                drawPage(job, w, h, band) { top ->
                    canvas.setMatrix(matrix(fit, top))
                    canvas.drawBitmap(bmp, 0f, 0f, paint) // transparent pixels stay on the white band
                }
            } finally {
                band.recycle()
            }
        } finally {
            bmp.recycle()
        }
        return 1
    }

    /** Feeds a page to the job, drawing each band on demand: `draw(top)` paints rows top.. onto the white band. */
    private fun drawPage(job: HbplJob, w: Int, h: Int, band: Bitmap, draw: (top: Int) -> Unit) {
        var top = -1
        job.addPage(w, h) { row, out ->
            if (top < 0 || row >= top + BAND_ROWS) {
                top = row
                band.eraseColor(Color.WHITE)
                draw(top)
            }
            band.getPixels(out, 0, w, 0, row - top, w, 1)
        }
    }

    private fun matrix(fit: Fit.Placement, top: Int) = Matrix().apply {
        val m = fit.m
        setValues(floatArrayOf(m[0].toFloat(), m[2].toFloat(), m[4].toFloat(), m[1].toFloat(), m[3].toFloat(), (m[5] - top).toFloat(), 0f, 0f, 1f))
    }

    /** A software bitmap, EXIF orientation applied, at most IMAGE_MAX_SIDE on its long side (powers of two). */
    private fun decode(context: Context, uri: Uri): Bitmap? {
        val cr = context.contentResolver
        if (Build.VERSION.SDK_INT >= 28) {
            // ImageDecoder applies the EXIF orientation itself
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(cr, uri)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE // drawn into a software canvas
                d.setTargetSampleSize(sampleSize(info.size.width, info.size.height))
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
        val o = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight) }
        val raw = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) } ?: return null
        val orientation = cr.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
            else -> return raw
        }
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).also { if (it !== raw) raw.recycle() }
    }

    private fun sampleSize(w: Int, h: Int): Int {
        var s = 1
        while (maxOf(w, h) / s > IMAGE_MAX_SIDE) s *= 2
        return s
    }
}
