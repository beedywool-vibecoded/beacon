/*
 * HBPL version 1 encoder for the Dell C1660w (and Dell 1250c, C1760, Epson AcuLaser C1700, Fuji
 * Xerox DocuPrint CP105): a Kotlin port of press/driver/foo2hbpl1.c.
 *
 * foo2hbpl1 was originally written by Dave Coffin in March 2014, part of Rick Richardson's
 * foo2zjs drivers. This port is a derived work and keeps its license:
 *
 * This program is free software; you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation; either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY;
 * without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See
 * the GNU General Public License for more details.
 */
package casa.mignon.beacon.print

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

// Pure Kotlin (no android.*), so the JVM tests compare its bytes with the native C binary. It is
// the C line for line: putbits, put_len, put_diff, start_doc and encode_page, plus do_file's input
// conversion (RGB the PPM way for colour, gray the PGM way with Ghostscript's pgmraw weights) and
// the default 8-pixel erase margins (-u 8,8,8,8). The page buffer keeps do_file's exact layout,
// (height + 2) rows with a pixel shifted one slot right, because the encoder's look-backs rely on
// it. One deliberate difference: reads past the end of the C buffer (the last run of a page can
// look up to 17056 pixels beyond it) are undefined in C; here they hit zero padding, which gives
// the same choice of direction (see `PAD`).

/** Paper sizes at 600 dpi, portrait: the sizes of foo2hbpl1's table, so the printer gets its paper code. */
enum class Paper(val width: Int, val height: Int) {
    A4(4961, 7016), LETTER(5100, 6600), LEGAL(5100, 8400), A5(3496, 4961), B5(4299, 6071), EXECUTIVE(4350, 6300);

    companion object {
        const val DPI = 600
    }
}

/** A growable bit stream: struct stream and putbits. Grows by doubling instead of +1 MB steps (same bytes). */
internal class BitStream(initial: Int = 1 shl 16) {
    var buf = ByteArray(initial)
    var off = 0
    private var bits = 0

    fun putbits(value: Int, nbits: Int) {
        if (off + 16 > buf.size) buf = buf.copyOf(buf.size * 2)
        var v = value
        var n = nbits
        if (bits != 0) {
            off--
            v = v or ((buf[off].toInt() and 0xFF) ushr (8 - bits) shl n)
            n += bits
        }
        bits = n and 7
        while (true) {
            n -= 8
            if (n <= 0) break
            buf[off++] = (v ushr n).toByte()
        }
        buf[off++] = (v shl -n).toByte()
    }
}

/**
 * The HBPL bit codes (foo2hbpl1's put_len and put_diff), separate from the page so the tests can
 * check edge values against the tables in the C comments.
 */
internal object HbplCodes {
    private val LEN = intArrayOf(1, 0, 2, 2, 2, 3, 4, 8, 4, 6, 0x14, 5, 10, 0x60, 7, 26, 0x1c0, 9, 50, 0x3b0, 10,
        66, 0x780, 11, 98, 0xf40, 12, 162, 0x7c00, 15, 674, 0xfc000, 20, 17058)
    private val DIFF = intArrayOf(2, 3, 3, 1, 4, 4, 3, 2, 8, 5, 3, 3, 16, 6, 3, 5, 48, 14, 4, 5, 80, 15, 4, 6, 129)

    /** Run lengths 1..17057; anything else writes nothing, like the C. */
    fun putLen(s: BitStream, v: Int) {
        if (v < 1 || v > 17057) return
        var c = 0
        while (v >= LEN[c + 3]) c += 3
        s.putbits(v - LEN[c] + LEN[c + 1], LEN[c + 2])
    }

    /** A byte difference, as the C's signed char (so 128 arrives as -128). */
    fun putDiff(s: BitStream, value: Byte) {
        val v = value.toInt()
        when (v) {
            0 -> return s.putbits(0, 3)
            1 -> return s.putbits(1, 3)
            -1 -> return s.putbits(2, 3)
        }
        val sign = if (v < 0) 1 else 0
        val abs = if (v < 0) -v else v
        var c = 0
        while (abs >= DIFF[c + 4]) c += 4
        s.putbits(DIFF[c + 1], DIFF[c + 2])
        s.putbits(sign, 1)
        s.putbits(abs - DIFF[c], DIFF[c + 3])
    }
}

/**
 * One print job: PJL header, pages, end. Usage:
 * ```
 * val job = HbplJob(color = false, jobName = "Shopping", user = "beacon", date = LocalDateTime.now())
 * job.addPage(Paper.A4.width, Paper.A4.height) { row, out -> /* fill out[0 until width] with ARGB */ }
 * val bytes = job.finish()
 * ```
 * Pixels are ARGB, alpha ignored (composite on white first). A page needs (height + 2) × width
 * bytes while it is encoded in gray (35 MB for A4), 4× that in colour; it is freed when addPage returns.
 * Not thread-safe; one job per print.
 */
class HbplJob(
    private val color: Boolean,
    jobName: String,
    user: String,
    private val date: LocalDateTime,
    private val host: String = "My Computer",
) {
    private val jobName = pjlString(jobName)
    private val user = pjlString(user)
    private val out = BitStream(1 shl 16) // used as a plain byte buffer: off is its length
    private var pageNum = 0
    private var mediaCode = 0
    private val pageStarts = ArrayList<IntArray>() // [start, end) of each page in `out`, from its header
    private var finished = false

    /** Pages added so far (copies included). */
    val pages: Int get() = pageNum

    /**
     * Encodes a page of width × height pixels; `rows(row, out)` fills `out` (width ARGB pixels)
     * for each row, top to bottom, called once per row. Returns the page's index for [repeatPage].
     */
    fun addPage(width: Int, height: Int, rows: (row: Int, out: IntArray) -> Unit): Int {
        check(!finished) { "The job is finished" }
        require(width in 128..20000 && height in 32..20000) { "Page size out of range: $width × $height" }
        val wide = -(-width and -8)
        val line = IntArray(width)
        // do_file: (height + 2) rows of `wide` slots; row r's pixel c at slot c + 1 of row r (the
        // last one spills into slot 0 of the next row). Plus zero padding for the last run's look-ahead.
        val slots = (height + 2) * wide
        if (color) {
            val img = IntArray(slots + PAD)
            for (row in 1..height) {
                rows(row - 1, line)
                val base = row * wide + 1
                for (col in 0 until width) {
                    val p = line[col]
                    val r = p ushr 16 and 0xFF; val g = p ushr 8 and 0xFF; val b = p and 0xFF
                    var k = b
                    if (k < r) k = r
                    if (k < g) k = g
                    // Bytes K C M Y, little-endian in the int like the C's memory (K first).
                    val kb = 255 - k
                    val c = if (k != 0) (k - r) * 255 / k else 255
                    val m = if (k != 0) (k - g) * 255 / k else 255
                    val y = if (k != 0) (k - b) * 255 / k else 255
                    img[base + col] = kb or (c shl 8) or (m shl 16) or (y shl 24)
                }
                // Left and right erase margins (Clip[0], Clip[2])
                for (i in 0 until CLIP) img[row * wide + 1 + i] = 0
                for (i in width - CLIP until wide) img[row * wide + 1 + i] = 0
            }
            img.fill(0, 1, 1 + wide * (CLIP + 1))
            img.fill(0, 1 + wide * (height - CLIP + 1), 1 + wide * (height - CLIP + 1) + wide * CLIP)
            encodePage(width, height, null, img)
        } else {
            val img = ByteArray(slots + PAD)
            for (row in 1..height) {
                rows(row - 1, line)
                val base = row * wide + 1
                for (col in 0 until width) {
                    val p = line[col]
                    // Ghostscript's color_rgb_to_gray, so a gray job matches gs -sDEVICE=pgmraw
                    val g = ((p ushr 16 and 0xFF) * 30 + (p ushr 8 and 0xFF) * 59 + (p and 0xFF) * 11 + 50) / 100
                    img[base + col] = (255 - g).toByte()
                }
                for (i in 0 until CLIP) img[row * wide + 1 + i] = 0
                for (i in width - CLIP until wide) img[row * wide + 1 + i] = 0
            }
            img.fill(0, 1, 1 + wide * (CLIP + 1))
            img.fill(0, 1 + wide * (height - CLIP + 1), 1 + wide * (height - CLIP + 1) + wide * CLIP)
            encodePage(width, height, img, null)
        }
        return pageStarts.size - 1
    }

    /**
     * Adds an already encoded page again (collated copies): its bytes with only the page number
     * changed, which is exactly what encoding it again gives.
     */
    fun repeatPage(index: Int) {
        check(!finished) { "The job is finished" }
        val (start, end) = pageStarts[index].let { it[0] to it[1] }
        val len = end - start
        while (out.off + len + 16 > out.buf.size) out.buf = out.buf.copyOf(out.buf.size * 2)
        val at = out.off
        System.arraycopy(out.buf, start, out.buf, at, len)
        out.off += len
        setle(out.buf, at + 33, 4, ++pageNum)
        pageStarts += intArrayOf(at, at + len)
    }

    /** The whole job. The job can't take more pages afterwards. */
    fun finish(): ByteArray {
        if (!finished) {
            writeAscii("B\u001b%-12345X@PJL EOJ\n") // main()'s last puts
            finished = true
        }
        return out.buf.copyOf(out.off)
    }

    private fun writeAscii(s: String) = writeBytes(s.toByteArray(Charsets.US_ASCII))

    private fun writeBytes(b: ByteArray, n: Int = b.size) {
        while (out.off + n + 16 > out.buf.size) out.buf = out.buf.copyOf(out.buf.size * 2)
        System.arraycopy(b, 0, out.buf, out.off, n)
        out.off += n
    }

    private fun startDoc() {
        val mname = arrayOf("", "NORMAL", "THICK", "HIGHQUALITY", "COAT2", "LABEL", "ENVELOPE", "RECYCLED",
            "NORMALREV", "THICKSIDE2", "HIGHQUALITYREV", "COATEDPAPER2REV", "RECYCLEREV")
        // Lines end with \n, not \r\n
        writeAscii(
            "\u001b%-12345X@PJL SET STRINGCODESET=UTF8\n" +
                "@PJL COMMENT DATE=${date.format(DATE)}\n" +
                "@PJL COMMENT TIME=${date.format(TIME)}\n" +
                "@PJL COMMENT DNAME=$jobName\n" +
                "@PJL JOB MODE=PRINTER\n" +
                "@PJL SET JOBATTR=\"@LUNA=$user\"\n" +
                "@PJL SET JOBATTR=\"@TRCH=OFF\"\n" +
                "@PJL SET DUPLEX=OFF\n" +
                "@PJL SET BINDING=LONGEDGE\n" +
                "@PJL SET IWAMANUALDUP=OFF\n" +
                "@PJL SET JOBATTR=\"@MSIP=${mname[mediaCode]}\"\n" +
                "@PJL SET RENDERMODE=${if (color) "COLOR" else "GRAYSCALE"}\n" +
                "@PJL SET ECONOMODE=OFF\n" +
                "@PJL SET RET=ON\n" +
                "@PJL SET JOBATTR=\"@IREC=OFF\"\n" +
                "@PJL SET JOBATTR=\"@TRAP=ON\"\n" +
                "@PJL SET JOBATTR=\"@JOAU=$user\"\n" +
                "@PJL SET JOBATTR=\"@CNAM=${hostString(host)}\"\n" +
                "@PJL SET COPIES=1\n" +
                "@PJL SET QTY=1\n" +
                "@PJL SET PAPERDIRECTION=SEF\n" +
                "@PJL SET RESOLUTION=600\n" +
                "@PJL SET BITSPERPIXEL=8\n" +
                "@PJL SET JOBATTR=\"@DRDM=XRC\"\n" +
                "@PJL SET JOBATTR=\"@TSCR=11\"\n" +
                "@PJL SET JOBATTR=\"@GSCR=11\"\n" +
                "@PJL SET JOBATTR=\"@ISCR=12\"\n" +
                "@PJL SET JOBATTR=\"@TTRC=11\"\n" +
                "@PJL SET JOBATTR=\"@GTRC=11\"\n" +
                "@PJL SET JOBATTR=\"@ITRC=12\"\n" +
                "@PJL SET JOBATTR=\"@TCPR=11\"\n" +
                "@PJL SET JOBATTR=\"@GCPR=11\"\n" +
                "@PJL SET JOBATTR=\"@ICPR=12\"\n" +
                "@PJL SET JOBATTR=\"@TUCR=11\"\n" +
                "@PJL SET JOBATTR=\"@GUCR=11\"\n" +
                "@PJL SET JOBATTR=\"@IUCR=12\"\n" +
                "@PJL SET JOBATTR=\"@BSPM=OFF\"\n" +
                "@PJL SET JOBATTR=\"@TDFT=0\"\n" +
                "@PJL SET JOBATTR=\"@GDFT=0\"\n" +
                "@PJL SET JOBATTR=\"@IDFT=0\"\n" +
                "@PJL ENTER LANGUAGE=HBPL\n",
        )
        writeBytes(byteArrayOf(0x41, 0x81.toByte(), 0xa1.toByte(), 0x00, 0x82.toByte(), 0xa2.toByte(), 0x07, 0x00,
            0x83.toByte(), 0xa2.toByte(), 0x01, 0x00))
    }

    /**
     * encode_page. `img8` (gray) or `img32` (colour, one int per KCMY pixel) is do_file's buffer;
     * the C's `image` pointer after its `image += (width+1)*deep` is slot `base` here.
     */
    private fun encodePage(origWidth: Int, height: Int, img8: ByteArray?, img32: IntArray?) {
        val head = ByteArray(90).also { h ->
            intArrayOf(
                0x43, 0x91, 0xa1, 0x00, 0x92, 0xa1, 0x01, 0x93, 0xa1, 0x01, 0x94, 0xa1,
                0x00, 0x95, 0xc2, 0x00, 0x00, 0x00, 0x00, 0x96, 0xa1, 0x00, 0x97, 0xc3,
                0x00, 0x00, 0x00, 0x00, 0x98, 0xa1, 0x00, 0x99, 0xa4, 0x01, 0x00, 0x00,
                0x00, 0x9a, 0xc4, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x9b,
                0xa1, 0x00, 0x9c, 0xa1, 0x01, 0x9d, 0xa1, 0x00, 0x9e, 0xa1, 0x02, 0x9f,
                0xa1, 0x05, 0xa0, 0xa1, 0x08, 0xa1, 0xa1, 0x00, 0xa2, 0xc4, 0x00, 0x00,
                0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x51, 0x52, 0xa3, 0xa1, 0x00, 0xa4,
                0xb1, 0xa4,
            ).forEachIndexed { i, b -> h[i] = b.toByte() }
        }
        val body = ByteArray(52).also { b ->
            intArrayOf(0x20, 0x00, 0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x10, 0x32, 0x04, 0x00,
                0xa1, 0x42, 0x00, 0x00, 0x00, 0x00, 0xff).forEachIndexed { i, v -> b[i] = v.toByte() }
        }
        val color = img32 != null
        val ci = if (color) 1 else 0
        val paper = paperCode(origWidth, height)
        if (mediaCode == 0) mediaCode = if (paper and 1 != 0) 6 else 1
        if (pageNum == 0) startDoc()
        head[12] = (paper shr 1).toByte()
        if (paper == 510) {
            setle(head, 15, 2, (origWidth * 254 + 300) / 600) // units of 0.1 mm
            setle(head, 17, 2, (height * 254 + 300) / 600)
            head[21] = 2
        }
        val margin = origWidth - 96
        val width = -(-origWidth and -8)
        setle(head, 33, 4, ++pageNum)
        setle(head, 39, 4, width)
        setle(head, 43, 4, height)
        setle(head, 70, 4, width)
        setle(head, 74, 4, height)
        head[55] = (9 + ci * 130).toByte()
        if (color) body[6] = 1 else body[4] = 8

        val deep = 1 + ci * 3
        val dirs = intArrayOf(-1, -width, -1 - width, 1 - width, if (color) 2 - width else -8)
        val rotor = intArrayOf(0, 1, 2, 3, 4)
        val w8 = width / 8

        // The "row has ink" bitmap, one bit per pixel, laid out like the C's (blank pointer + 1).
        val blank = ByteArray((height + 2) * w8 + PAD_BLANK)
        blank.fill((-ci).toByte(), 0, w8 + 1)
        for (row in 1..height) {
            val rs = row * width // row start in slots
            // Slot 1 (the pixel at column 0) is forced to all ones
            if (color) img32!![rs + 1] = -1 else img8!![rs + 1] = -1
            // Any nonzero 32-bit word from byte 8 up to the row's end
            var ink = false
            if (color) {
                for (s in rs + 2 until rs + width) if (img32!![s] != 0) { ink = true; break }
            } else {
                for (s in rs + 8 until rs + width) if (img8!![s].toInt() != 0) { ink = true; break }
            }
            if (ink) {
                var col = 12
                while (col < margin / 8) { blank[1 + row * w8 + col] = -1; col++ }
                blank[1 + row * w8 + col] = (-2 shl (margin.inv() and 7)).toByte()
            }
        }
        // memset(image, -color, (width+1)*deep), then image += (width+1)*deep
        if (color) img32!!.fill(-1, 0, width + 1) else img8!!.fill(0, 0, width + 1)
        val base = width + 1
        val bbase = 1 + w8

        val streams = Array(deep + 1) { BitStream(if (it == 0) 1 shl 16 else 1 shl 18) }
        val tok = streams[0]
        val total = width * height
        var hsel = 0
        var off = 0
        var bit = 0
        var stat = 0
        fun putToken(x: Int) {
            val h = HUFF[hsel][x]
            tok.putbits(h shr 4, h and 15)
        }
        while (off < total) {
            var bdir = 0
            var brun = 0
            for (dir in 0 until 5) {
                val d = dirs[rotor[dir]]
                var run = 0
                var p = base + off // image slot of off+run
                var b = off // blank bit of off+run
                while (run < 17057) {
                    if (color) {
                        if (img32!![p] != img32[p + d]) break
                    } else if (img8!![p] != img8[p + d]) break
                    val q = b + d
                    if ((blank[bbase + (b shr 3)].toInt() shl (b and 7)) and 128 !=
                        (blank[bbase + (q shr 3)].toInt() shl (q and 7)) and 128) break
                    run++; p++; b++
                }
                if (run > brun) { bdir = dir; brun = run }
            }
            if (brun == 0) {
                putToken(5)
                val p = base + off
                if (color) {
                    val cur = img32!![p]; val prev = img32[p - 1]
                    for (i in 0 until 4) HbplCodes.putDiff(streams[1 + i], ((cur ushr (8 * i)) - (prev ushr (8 * i))).toByte())
                } else {
                    HbplCodes.putDiff(streams[1], (img8!![p] - img8[p - 1]).toByte())
                }
                bit = 0
                off++
                stat--
                continue
            }
            if (brun > total - off) brun = total - off
            if (bdir != 0) {
                val j = rotor[bdir]
                for (i in bdir downTo 1) rotor[i] = rotor[i - 1]
                rotor[0] = j
            }
            if ((off - 1 + brun) / width != (off - 1) / width) {
                if (Math.abs(stat) > 8 && ((stat shr 31) and 1) != hsel) {
                    hsel = hsel xor 1
                    putToken(6)
                }
                stat = 0
            }
            if (bdir == bit) stat++
            putToken(bdir - bit)
            HbplCodes.putLen(tok, brun)
            bit = if (brun < 17057) 1 else 0
            off += brun
        }

        tok.putbits(0xff, 8)
        var sum = 48
        for (i in 0..deep) {
            streams[i].putbits(0xff, 8)
            streams[i].off--
            setle(body, 32 + i * 4, 4, streams[i].off)
            sum += streams[i].off
        }
        val big = if (sum > 0xffff) 1 else 0
        head[85] = (0xa2 + big * 2).toByte()
        setle(head, 86, 4, sum)
        val start = out.off
        writeBytes(head, 88 + big * 2)
        writeBytes(body, 48)
        for (s in streams) writeBytes(s.buf, s.off)
        writeAscii("SD")
        pageStarts += intArrayOf(start, out.off)
    }

    companion object {
        /** Erase margins of -u 8,8,8,8 (the C's default Clip), all four sides. */
        private const val CLIP = 8
        /** Zeros after the page: the longest look-ahead is a 17057 run (C: reads beyond the buffer). */
        private const val PAD = 17064
        private const val PAD_BLANK = 17064 / 8 + 8
        private val DATE = DateTimeFormatter.ofPattern("MM/dd/yyyy")
        private val TIME = DateTimeFormatter.ofPattern("HH:mm:ss")
        private val HUFF = arrayOf(
            intArrayOf(0x01, 0x63, 0x1c5, 0x1d5, 0x1e5, 0x22, 0x3e6, 0), // text and graphics
            intArrayOf(0x22, 0x63, 0x1c5, 0x1d5, 0x1e5, 0x01, 0x3e6, 0), // images
        )
        // Official sizes to the nearest 1/600 inch; the printer accepts ±1.5 mm (35/600 inch)
        private val PAPERS = intArrayOf(
            0, 5100, 6600, // Letter
            2, 5100, 8400, // Legal
            4, 4961, 7016, // A4
            6, 4350, 6300, // Executive
            13, 2475, 5700, // #10 envelope
            15, 2325, 4500, // Monarch envelope
            17, 3827, 5409, // C5 envelope
            19, 2599, 5197, // DL envelope
            22, 4299, 6071, // B5 JIS
            30, 3496, 4961, // A5
            410, 5100, 7800, // Folio
        )

        /** The printer's paper code for a page size (last match of the C's table), 510 = custom size. */
        internal fun paperCode(width: Int, height: Int): Int {
            var paper = 510
            for (i in PAPERS.indices step 3)
                if (Math.abs(width - PAPERS[i + 1]) < 36 && Math.abs(height - PAPERS[i + 2]) < 36) paper = PAPERS[i]
            return paper
        }

        internal fun setle(b: ByteArray, at: Int, size: Int, value: Int) {
            var v = value
            for (i in 0 until size) { b[at + i] = v.toByte(); v = v shr 8 }
        }

        /**
         * A string safe inside a PJL line's quotes (press's pjlString): printable ASCII, no quotes or
         * backslashes, trimmed, at most 40 characters; accented letters keep their base letter.
         */
        fun pjlString(s: String?): String =
            java.text.Normalizer.normalize(s ?: "", java.text.Normalizer.Form.NFKD)
                .filter { it in ' '..'~' && it != '"' && it != '\\' }
                .trim()
                .take(40)

        // The C copies uname's nodename (up to 127 bytes); keep it printable too.
        private fun hostString(s: String) = s.filter { it in ' '..'~' && it != '"' }.take(127)
    }
}
