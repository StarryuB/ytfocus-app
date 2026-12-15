package com.ytfocus.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pixel measurement for the Hex parity harness.
 *
 * The target is not a hand-written number: it is measured off Hex's own published Android screenshot
 * (tools/hexpixel/ref/03-settings.png, MIT, from github.com/anomalyco/hex). The same code measures that
 * frame and a rendered YTFocus screen, so both sides go through one algorithm and one unit.
 *
 * Everything is region-based on purpose. Two different apps' screenshots can only be compared where the
 * regions correspond: the page margin, a card's box and corner, the pitch between rows, a text line's cap
 * height and stroke, an ink fill. Each metric below is such a measurement, taken in dp at the frame's own
 * density so a 2.625 px/dp frame and a 3 px/dp capture land on one scale.
 */
object HexPixel {

    /** An ARGB image as a flat array; row-major, [y * w + x]. */
    class Img(val w: Int, val h: Int, val argb: IntArray) {
        fun at(x: Int, y: Int): Int = argb[y * w + x]
    }

    data class Box(val l: Int, val t: Int, val r: Int, val b: Int) {
        val w get() = r - l + 1
        val h get() = b - t + 1
    }

    fun loadPng(file: File): Img {
        val bmp = BitmapFactory.decodeFile(file.path) ?: error("cannot decode ${file.path}")
        return fromBitmap(bmp)
    }

    fun loadPng(bytes: ByteArray): Img {
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("cannot decode bytes")
        return fromBitmap(bmp)
    }

    private fun fromBitmap(bmp: Bitmap): Img {
        val w = bmp.width; val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        return Img(w, h, px)
    }

    /* ---------- colour ---------- */

    fun dist(a: Int, b: Int): Int {
        val dr = abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF))
        val dg = abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF))
        val db = abs((a and 0xFF) - (b and 0xFF))
        return dr + dg + db
    }

    fun near(a: Int, b: Int, tol: Int = 12) = dist(a, b) <= tol

    fun hex(c: Int) = String.format("#%06X", c and 0xFFFFFF)

    fun luminance(c: Int): Double {
        val r = (c shr 16 and 0xFF) / 255.0; val g = (c shr 8 and 0xFF) / 255.0; val b = (c and 0xFF) / 255.0
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /** Most common colours, most frequent first, at most [n]. */
    fun palette(img: Img, n: Int = 16): List<Pair<Int, Int>> {
        val counts = HashMap<Int, Int>(4096)
        for (c in img.argb) counts[c] = (counts[c] ?: 0) + 1
        return counts.entries.sortedByDescending { it.value }.take(n).map { it.key to it.value }
    }

    /* ---------- regions ---------- */

    /** Rows where at least [minCount] pixels match [color]; contiguous runs, merged across gaps < [mergePx]. */
    fun rowBands(img: Img, color: Int, tol: Int, minCount: Int, mergePx: Int = 2): List<IntRange> {
        val out = ArrayList<IntRange>()
        var start = -1; var last = -1
        for (y in 0 until img.h) {
            var n = 0
            val base = y * img.w
            for (x in 0 until img.w) if (near(img.argb[base + x], color, tol)) n++
            if (n >= minCount) {
                if (start < 0) start = y else if (y - last > mergePx) { out.add(start..last); start = y }
                last = y
            }
        }
        if (start >= 0) out.add(start..last)
        return out
    }

    /** Bounding box of the pixels matching [color] inside [rows]. */
    fun boxOfRows(img: Img, rows: IntRange, color: Int, tol: Int): Box? {
        var l = Int.MAX_VALUE; var r = -1
        for (y in rows) {
            val base = y * img.w
            for (x in 0 until img.w) if (near(img.argb[base + x], color, tol)) { if (x < l) l = x; if (x > r) r = x }
        }
        return if (r < 0) null else Box(l, rows.first, r, rows.last)
    }

    /**
     * Corner radius of a filled box, read off its top edge: the first filled pixel of the box's topmost row
     * sits at left + radius, because that row is the flat part between the two corner arcs.
     */
    fun radius(img: Img, box: Box, color: Int, tol: Int = 14): Int {
        val base = box.t * img.w
        for (x in box.l..box.r) if (near(img.argb[base + x], color, tol)) return x - box.l
        return -1
    }

    /** The longest contiguous run of [color] in row [y]. */
    /**
     * Ink width of the leftmost piece of text in [box], with gaps under [gapPx] bridged: the label, not a chevron
     * standing far to the right of it. Two images drawing the same string at the same size have the same width, and
     * a width is a long baseline: one pixel of antialiasing on a 100 px word is 1%, where one pixel of x-height is
     * 5%. That resolution is what lets type be held to a fraction of a sp.
     */
    fun textWidth(img: Img, box: Box, bg: Int, gapPx: Int, thr: Int = 90): Int {
        var first = -1; var last = -1; var gap = 0
        for (x in box.l..box.r) {
            var ink = false
            for (y in box.t..box.b) if (dist(img.at(x, y), bg) > thr) { ink = true; break }
            if (ink) { if (first < 0) first = x; last = x; gap = 0 }
            else if (first >= 0) { gap++; if (gap > gapPx) break }
        }
        return if (first < 0 || last < first) 0 else last - first + 1
    }

    /**
     * The rightmost run of text inside [box], with gaps under [gapPx] bridged: on a header that puts a glyph before
     * the word (Hex draws the app icon before its title and a check mark before its status), the word is the rightmost
     * piece, and the glyph is a blob the type must not be read off. Null when the box holds a single piece.
     */
    fun rightCluster(img: Img, box: Box, bg: Int, gapPx: Int, thr: Int = 90): Box? {
        var right = -1
        for (x in box.r downTo box.l) {
            var ink = false
            for (y in box.t..box.b) if (dist(img.at(x, y), bg) > thr) { ink = true; break }
            if (ink) { right = x; break }
        }
        if (right < 0) return null
        var left = right; var gap = 0
        var x = right
        while (x >= box.l) {
            var ink = false
            for (y in box.t..box.b) if (dist(img.at(x, y), bg) > thr) { ink = true; break }
            if (ink) { left = x; gap = 0 } else { gap++; if (gap > gapPx) break }
            x--
        }
        if (left <= box.l) return null
        var t = Int.MAX_VALUE; var b = -1
        for (yy in box.t..box.b) for (xx in left..right) if (dist(img.at(xx, yy), bg) > thr) { if (yy < t) t = yy; if (yy > b) b = yy }
        return if (b < t) null else Box(left, t, right, b)
    }

    fun longestRun(img: Img, y: Int, color: Int, tol: Int = 10): Int {
        var best = 0; var run = 0
        val base = y * img.w
        for (x in 0 until img.w) {
            if (near(img.argb[base + x], color, tol)) { run++; if (run > best) best = run } else run = 0
        }
        return best
    }

    /**
     * Cards are the wide uniform bands of a page. Colour frequency alone cannot find them: on a dark page the 1 dp
     * rules cover about 4% of the screen and the off-state of eight switches is not far behind, so the second most
     * common colour is not reliably the card fill; and a page with no card would hand the part to the button.
     * A row is a card row when its own most common colour is neither the page nor the ink and runs across most of
     * the content width.
     */
    fun cardBands(img: Img, page: Int, ink: Int, mergePx: Int): List<Pair<IntRange, Int>> {
        val out = ArrayList<Pair<IntRange, Int>>()
        var start = -1; var last = -1
        val bandColours = HashMap<Int, Int>(8)
        val wide = (img.w * 0.7).toInt()
        fun close() {
            if (start >= 0) {
                /* the band's colour is the one most of its rows had: a rule line inside a card is 1 dp tall and must
                   not name the card */
                out.add(start..last to (bandColours.maxByOrNull { it.value }?.key ?: page))
                bandColours.clear()
            }
        }
        for (y in 0 until img.h) {
            val counts = HashMap<Int, Int>(256)
            val base = y * img.w
            for (x in 0 until img.w) { val c = img.argb[base + x]; counts[c] = (counts[c] ?: 0) + 1 }
            var rowColour = page
            var isCard = false
            for (e in counts.entries.sortedByDescending { it.value }.take(3)) {
                /* a shade within antialiasing distance of the page is still the page: a text row is not a card */
                if (dist(e.key, page) <= 12 || near(e.key, ink, 30)) continue
                /* the colour has to own most of the row, not be one unbroken run: a row of text inside a card still
                   belongs to the card, and its glyphs split the fill into short runs */
                if (e.value >= wide) { rowColour = e.key; isCard = true; break }
            }
            if (isCard) {
                if (start < 0) { start = y } else if (y - last > mergePx) { close(); start = y }
                last = y
                bandColours[rowColour] = (bandColours[rowColour] ?: 0) + 1
            }
        }
        close()
        return out
    }

    /**
     * x-height of a text line: the most common non-zero column height. Most letters of any word are lowercase and
     * share it, so unlike a cap height it does not move with the words, and a calibration at a known size turns it
     * into a size in sp.
     */
    fun xHeight(img: Img, box: Box, bg: Int, thr: Int = 90): Int {
        val runs = ArrayList<Int>()
        for (x in box.l..box.r) {
            var run = 0; var colMax = 0
            for (y in box.t..box.b) {
                if (dist(img.at(x, y), bg) > thr) { run++; if (run > colMax) colMax = run } else run = 0
            }
            if (colMax > 1) runs.add(colMax)
        }
        if (runs.isEmpty()) return 0
        /* Columns that only cross a horizontal stroke carry a few pixels; the letter bodies carry the x-height, and
           a capital or an ascender carries the cap height. The shortest body is the x-height, which is what most
           letters of any word share, so it does not move when the words do. */
        val body = runs.filter { it >= runs.max() * 0.6 }
        return body.minOrNull() ?: runs.max()
    }

    /**
     * Longest vertical run of ink inside [box] against [bg]: the cap height of the line it crosses.
     *     * This is a raster reading of type, so it carries about a pixel of antialiasing slack at each end and it is
     * read from different words on the two apps. The harness therefore holds type to ±1.6 sp; the exact sp values
     * are pinned by HexTokensTest and HexSpacingGuardTest, and this bound catches a whole size step of drift.
     */
    fun capHeight(img: Img, box: Box, bg: Int, thr: Int = 90): Int {
        var best = 0
        for (x in box.l..box.r) {
            var run = 0
            for (y in box.t..box.b) {
                if (dist(img.at(x, y), bg) > thr) { run++; if (run > best) best = run } else run = 0
            }
        }
        return best
    }

    /**
     * The columns of a line that hold type: the leading and trailing narrow clusters (Hex's header icon, a row's
     * chevron) are dropped, so the cap height below is read off words and not off a glyph or an icon.
     */
    fun capRegion(img: Img, box: Box, bg: Int, thr: Int = 90): Box {
        val cols = IntArray(box.w)
        for (x in box.l..box.r) for (y in box.t..box.b) if (dist(img.at(x, y), bg) > thr) cols[x - box.l]++
        val clusters = ArrayList<IntRange>()
        var s = -1
        for (i in cols.indices) {
            if (cols[i] > 0) { if (s < 0) s = i } else if (s >= 0) { clusters.add(s..(i - 1)); s = -1 }
        }
        if (s >= 0) clusters.add(s..(cols.size - 1))
        if (clusters.isEmpty()) return box
        val narrow = (box.w * 0.15).toInt()
        var first = 0; var last = clusters.size - 1
        if (clusters.size > 1 && clusters.first().last - clusters.first().first < narrow) first = 1
        if (clusters.size > 1 && last > first && clusters.last().last - clusters.last().first < narrow) last--
        return Box(box.l + clusters[first].first, box.t, box.l + clusters[last].last, box.b)
    }

    /**
     * Stroke thickness as a fraction of cap height: twice the ink area over the number of ink edges. This is the
     * classic way to read a weight off a raster, and unlike ink coverage it does not move with the words.
     */
    fun stroke(img: Img, box: Box, bg: Int, cap: Int, thr: Int = 90): Double {
        if (cap <= 0 || box.w <= 0) return 0.0
        var ink = 0; var edges = 0
        for (y in box.t..box.b) {
            var prev = false
            for (x in box.l..box.r) {
                val on = dist(img.at(x, y), bg) > thr
                if (on) ink++
                if (on != prev) edges++
                prev = on
            }
            if (prev) edges++
        }
        if (edges == 0) return 0.0
        return 2.0 * ink / edges / cap
    }

    /** The colour that stands out most from [bg] inside [box]: the ink of a text line. */
    fun inkColor(img: Img, box: Box, bg: Int, minCount: Int = 6): Int {
        val counts = HashMap<Int, Int>()
        for (y in box.t..box.b) for (x in box.l..box.r) {
            val c = img.at(x, y)
            if (dist(c, bg) > 60) counts[c] = (counts[c] ?: 0) + 1
        }
        return counts.entries.filter { it.value >= minCount }.maxByOrNull { dist(it.key, bg) }?.key
            ?: counts.maxByOrNull { it.value }?.key ?: bg
    }

    /* ---------- the measurement set ---------- */

    class Measured(
        val density: Float,
        val page: Int,
        val sheet: Int,
        val ink: Int,
        val quiet: Int,
        val rule: Int,
        val cards: List<Box>,
        val gapsPx: List<Int>,
        val rowPitchPx: List<Int>,
        val radiusPx: Int,
        val titleCapPx: Int,
        val rowCapPx: Int,
        val statusCapPx: Int,
        val buttonCapPx: Int,
        val titleX: Int,
        val rowX: Int,
        val statusX: Int,
        val buttonX: Int,
        val button: Box?,
        val buttonRadiusPx: Int,
        /* ink width of the same four lines: the type metric with sub-pixel resolution (see textWidth) */
        val titleW: Int = 0,
        val rowW: Int = 0,
        val statusW: Int = 0,
        val buttonW: Int = 0,
        val titleStroke: Double,
        val rowStroke: Double,
        val buttonStroke: Double,
        val textLines: List<Box>
    ) {
        fun dp(px: Int) = px / density.toDouble()
        fun sideMarginDp() = cards.firstOrNull()?.let { dp(it.l) } ?: -1.0
        fun cardWidthDp() = cards.firstOrNull()?.let { dp(it.w) } ?: -1.0
        fun gapDp() = gapsPx.firstOrNull()?.let { dp(it) } ?: -1.0
        fun rowPitchDp() = rowPitchPx.firstOrNull()?.let { dp(it) } ?: -1.0
        fun radiusDp() = dp(radiusPx)
        fun titleCapDp() = dp(titleCapPx)
        fun rowCapDp() = dp(rowCapPx)
        fun statusCapDp() = dp(statusCapPx)
        fun buttonCapDp() = dp(buttonCapPx)
        fun buttonHeightDp() = button?.let { dp(it.h) } ?: -1.0
        fun buttonRadiusDp() = dp(buttonRadiusPx)
        fun sp(capPx: Int) = dp(capPx) / CAP_RATIO
    }

    /** Inter's cap height as a fraction of the em: 31 px at 16 sp on Hex's 2.625 px/dp frame. */
    const val CAP_RATIO = 0.727

    /** A pixel is text when it differs from both surfaces by more than this; 100 keeps a 1 dp rule out. */
    private const val TEXT_MIN = 100

    fun measure(img: Img, density: Float): Measured {
        val pal = palette(img, 16)
        /* The page colour is read at the middle of the top edge: that is the status bar of a device screenshot or
           the page padding of a capture, and unlike a corner pixel it is never a rounded display corner. */
        val page = img.at(img.w / 2, 2)
        val pageLum = luminance(page)
        // ink is whatever stands out furthest from the page among colours that cover a real area; this works in
        // both palettes (light: the darkest text, dark: the lightest text)
        val ink = pal.filter { it.second > 300 }.maxByOrNull { abs(luminance(it.first) - pageLum) }?.first ?: page
        // the sheet is the colour of the cards the page actually draws; a page without a card has no sheet
        val bands = cardBands(img, page, ink, mergePx = (6 * density).toInt())
        val sheet = bands.groupBy { it.second }.maxByOrNull { g -> g.value.sumOf { it.first.last - it.first.first } }?.key ?: page

        fun isText(c: Int) = dist(c, page) > TEXT_MIN && dist(c, sheet) > TEXT_MIN

        val cards = bands.mapNotNull { (rows, colour) -> boxOfRows(img, rows, colour, 10) }.filter { it.w > img.w / 2 }
        val gaps = cards.zipWithNext().map { it.second.t - it.first.b - 1 }

        // the rule: the colour of a long horizontal line inside the widest card
        val widest = cards.maxByOrNull { it.h }
        var rule = sheet
        if (widest != null) {
            for (y in widest.t + 2 until widest.b - 1) {
                val base = y * img.w
                var bestRun = 0; var run = 0; var colour = sheet
                for (x in widest.l..widest.r) {
                    if (!near(img.argb[base + x], sheet, 12)) { run++; if (run > bestRun) { bestRun = run; colour = img.argb[base + x] } } else run = 0
                }
                if (bestRun > widest.w / 2) { rule = colour; break }
            }
        }
        val ruleRows = if (widest != null) rowBands(img, rule, 20, widest.w / 2).filter { it.first > widest.t && it.last < widest.b } else emptyList()
        val pitches = ruleRows.zipWithNext().map { it.second.first - it.first.first }.sorted()

        val radius = if (cards.isNotEmpty()) radius(img, cards.first(), sheet, 12) else -1

        // text lines: rows holding text pixels anywhere on the screen
        val textRows = ArrayList<IntRange>()
        var start = -1; var last = -1
        for (y in 0 until img.h) {
            var n = 0
            val base = y * img.w
            for (x in 0 until img.w) if (isText(img.argb[base + x])) n++
            if (n >= 3) { if (start < 0) start = y else if (y - last > 2) { textRows.add(start..last); start = y }; last = y }
        }
        if (start >= 0) textRows.add(start..last)
        val lines = ArrayList<Box>()
        for (r in textRows) {
            var l = Int.MAX_VALUE; var rr = -1
            for (y in r) { val base = y * img.w; for (x in 0 until img.w) if (isText(img.argb[base + x])) { if (x < l) l = x; if (x > rr) rr = x } }
            if (rr > l && r.last - r.first > 4) lines.add(Box(l, r.first, rr, r.last))
        }

        // the primary button: the biggest ink-filled box
        val button = lines.filter { it.h > 30 * density && it.w > img.w / 2 }.maxByOrNull { it.w.toLong() * it.h }
        val buttonRadius = button?.let { radius(img, it, ink, 30) } ?: -1

        /* Text above the button: the title is the tallest line and the status line the last one below it. Both carry a
           glyph beside them on Hex's own header (the app icon before the title, a check mark before the status) and that
           glyph is a separate box on the same rows, so a tie on height or on top is broken by width: the word is always
           the wider of the two. Reading the glyph as the word is what made the reference title read as the icon body. */
        val above = lines.filter { button == null || it.b < button.t }
        val tallest = above.maxOfOrNull { it.h } ?: 0
        val titleBand = above.filter { it.h >= tallest - 3 }.maxByOrNull { it.w }
        val belowTitle = above.filter { it != titleBand }
        val lowest = belowTitle.maxOfOrNull { it.t } ?: 0
        val statusBand = belowTitle.filter { it.t >= lowest - 3 }.maxByOrNull { it.w }
        /* both bands can hold a glyph before the word (Hex's icon, its check mark): the word is the rightmost piece */
        val gapWord = (6 * density).toInt()
        val title = titleBand?.let { b -> rightCluster(img, b, if (cards.any { b.t >= it.t && b.b <= it.b && b.l >= it.l && b.r <= it.r }) sheet else page, gapWord) } ?: titleBand
        val status = statusBand?.let { b -> rightCluster(img, b, if (cards.any { b.t >= it.t && b.b <= it.b && b.l >= it.l && b.r <= it.r }) sheet else page, gapWord, 60) } ?: statusBand

        /* Cap height is read off the type only: Hex's header row starts with the app icon and a row ends with a
           chevron, and neither is type. */
        fun capOf(box: Box, bg: Int, thr: Int = 90): Int = capHeight(img, box, bg, thr)

        fun bgOf(box: Box): Int = if (cards.any { box.t >= it.t && box.b <= it.b && box.l >= it.l && box.r <= it.r }) sheet else page

        val titleCap = title?.let { capOf(it, bgOf(it)) } ?: 0
        val statusCap = status?.let { capOf(it, bgOf(it), 60) } ?: 0
        val rowLine = cards.firstOrNull()?.let { c -> lines.firstOrNull { it.t > c.t && it.b < c.b } }
        val rowCap = rowLine?.let { capOf(it, sheet) } ?: 0
        val buttonCap = button?.let { capOf(it, ink, maxOf(dist(ink, page) / 2, 90)) } ?: 0

        /* The x-height of the same four lines: it is what most letters of any word share, so it survives the two
           apps carrying different words. The test turns it into sp with a calibration at a known size. */
        val titleX = title?.let { xHeight(img, it, bgOf(it)) } ?: 0
        val statusX = status?.let { xHeight(img, it, bgOf(it), 60) } ?: 0
        val rowX = rowLine?.let { xHeight(img, it, sheet) } ?: 0
        /* The button label is the page colour on the ink fill in both palettes: half the ink-to-page distance keeps
           antialiasing out of the reading on both sides. */
        val buttonThr = maxOf(dist(ink, page) / 2, 90)
        /* The button fill is mostly empty: the label's x-height is read inside the tight box of the glyphs, else the
           fill's own rounded edge would be the most common column. */
        /* The button's rounded corners show the page colour, so the scan for the label stays inside a corner radius
           of the edge: else the tight box is the whole button and the "label" is a corner. */
        val buttonInset = (14 * density).toInt()
        val buttonGlyphs = button?.let { b ->
            var l = Int.MAX_VALUE; var r = -1; var t = Int.MAX_VALUE; var bt = -1
            for (y in (b.t + buttonInset)..(b.b - buttonInset)) for (x in (b.l + buttonInset)..(b.r - buttonInset)) if (dist(img.at(x, y), page) <= 60) {
                if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > bt) bt = y
            }
            if (r < 0) null else Box(l, t, r, bt)
        }
        val buttonX = buttonGlyphs?.let { xHeight(img, it, ink, buttonThr) } ?: 0

        /* The same four lines by ink width: a gap of 6 dp bridges the space inside a word and the gap between two
           words of a label, and stops before a chevron sitting at the far edge of the row. */
        val gapPx = (6 * density).toInt()
        val titleW = title?.let { textWidth(img, it, bgOf(it), gapPx) } ?: 0
        val statusW = status?.let { textWidth(img, it, bgOf(it), gapPx, 60) } ?: 0
        val rowW = rowLine?.let { textWidth(img, it, sheet, gapPx) } ?: 0
        val buttonW = buttonGlyphs?.let { textWidth(img, it, ink, gapPx, buttonThr) } ?: 0

        return Measured(
            density, page, sheet, ink, status?.let { inkColor(img, it, bgOf(it)) } ?: ink, rule,
            cards, gaps, pitches, radius, titleCap, rowCap, statusCap, buttonCap,
            titleX, rowX, statusX, buttonX, button, buttonRadius,
            titleW, rowW, statusW, buttonW,
            title?.let { stroke(img, it, bgOf(it), titleCap) } ?: 0.0,
            rowLine?.let { stroke(img, it, sheet, rowCap) } ?: 0.0,
            button?.let { stroke(img, it, ink, buttonCap, buttonThr) } ?: 0.0,
            lines
        )
    }

    /* ---------- comparison ---------- */

    data class Row(val metric: String, val hex: Double, val ours: Double, val tol: Double, val unit: String) {
        val delta get() = ours - hex
        val pass get() = abs(delta) <= tol
    }

    class Tol(
        /** one dp is 2.6 px on the reference frame: a card edge lands within a pixel of Hex's */
        val geometryDp: Double = 1.0,
        /** a 14 dp arc read off a 2.625 px/dp raster, from two different card shapes: ±2.5 dp */
        val radiusDp: Double = 2.5,
        /** x-heights are read from different words: with a calibration the method resolves about a third of a sp */
        val typeSp: Double = 0.35,
        val stroke: Double = 0.07
    )

    /**
     * The metrics every screen is held to, in the order a reader looks at a page: the frame, then the blocks,
     * then the weight of the type on them. Type sizes are NOT here: a screen carries different words from the
     * reference frame ("YTFocus" against "Hex"), and an x-height read off different words is not the same
     * measurement on the two sides. They are measured by [typeRows] on a probe that draws the frame's own
     * strings instead.
     */
    fun compare(hex: Measured, ours: Measured, tol: Tol = Tol()): List<Row> {
        return listOf(
            Row("side margin", hex.sideMarginDp(), ours.sideMarginDp(), tol.geometryDp, "dp"),
            Row("card width", hex.cardWidthDp(), ours.cardWidthDp(), tol.geometryDp, "dp"),
            Row("block gap", hex.gapDp(), ours.gapDp(), tol.geometryDp, "dp"),
            Row("row pitch", hex.rowPitchDp(), ours.rowPitchDp(), tol.geometryDp, "dp"),
            Row("card radius", hex.radiusDp(), ours.radiusDp(), tol.radiusDp, "dp"),
            Row("button height", hex.buttonHeightDp(), ours.buttonHeightDp(), tol.geometryDp, "dp"),
            Row("button radius", hex.buttonRadiusDp(), ours.buttonRadiusDp(), tol.radiusDp, "dp"),
            Row("title stroke", hex.titleStroke, ours.titleStroke, tol.stroke, "cap"),
            Row("row label stroke", hex.rowStroke, ours.rowStroke, tol.stroke, "cap"),
            Row("button label stroke", hex.buttonStroke, ours.buttonStroke, tol.stroke, "cap")
        )
    }

    /**
     * Type sizes, read off two images that carry the SAME strings at the same sizes: the reference frame and a
     * probe that draws the frame's own words (its title, a row label, its status line, its button label) with our
     * tokens. [pxPerSp] is one sp of x-height on the reference, read from its own row label (Hex's source sets that
     * label at 16 sp); applying the same factor to the probe is what makes this a comparison of the same
     * measurement, so a delta means the two apps draw that word differently, not that the words differ.
     */
    fun typeRows(hex: Measured, probe: Measured, hexSp: Map<String, Double>, tol: Tol = Tol()): List<Row> {
        /* [hexSp] is Hex's own size for each role, read from its source (HexSettings.kt: title 26, row label 16,
           status 14, primary button label 16). The probe's size is that number scaled by the width ratio of the same
           string: the two images carry the same words, so a width difference is a size difference. */
        fun sizeOf(role: String, hexW: Int, probeW: Int): Row {
            val want = hexSp.getValue(role)
            val got = if (hexW > 0 && probeW > 0) want * probeW / hexW else 0.0
            return Row("$role size", want, got, tol.typeSp, "sp")
        }
        return listOf(
            sizeOf("title", hex.titleW, probe.titleW),
            sizeOf("row label", hex.rowW, probe.rowW),
            sizeOf("status", hex.statusW, probe.statusW),
            sizeOf("button label", hex.buttonW, probe.buttonW)
        )
    }

    /** Colour rows are compared separately: light comes from the frame's pixels, dark from Hex's night palette. */
    fun colors(hex: Measured, ours: Measured): List<Triple<String, Int, Int>> = listOf(
        Triple("page", hex.page, ours.page),
        Triple("sheet", hex.sheet, ours.sheet),
        Triple("ink", hex.ink, ours.ink),
        Triple("quiet", hex.quiet, ours.quiet),
        Triple("rule", hex.rule, ours.rule)
    )

    /** A corner measurement for a rounded box, kept for the report's sanity check. */
    fun areaRadius(img: Img, box: Box, color: Int, tol: Int = 14): Int {
        var missing = 0
        val n = minOf(60, box.w / 2, box.h / 2)
        for (dy in 0 until n) for (dx in 0 until n) if (!near(img.at(box.l + dx, box.t + dy), color, tol)) missing++
        return sqrt(missing / (1 - Math.PI / 4)).toInt()
    }
}
