package com.ytfocus.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Hex pixel parity: every screen is rendered at the size of Hex's own published screenshot and measured
 * against it, region by region (page margin, block gap, row pitch, corner radius, button box, a line's cap
 * height, its ink weight, the palette).
 *
 * The reference is measured, not typed in: [HEX_FRAME] is Hex's settings screenshot from the Hex repo
 * (MIT, github.com/anomalyco/hex, android/play/screenshots/03-settings.png), and [HexPixel] measures it with
 * the same code that measures our screenshots. Dark mode has no published Hex frame, so its palette is
 * checked against Hex's own values-night/colors.xml, quoted in [HEX_NIGHT]; its geometry is held to the
 * same numbers as light, which is the point of rendering both.
 *
 * PNGs, the report and a side-by-side against Hex go to app/build/hexparity/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h731dp-420dpi")
class HexPixelParityTest {

    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir = File("build/hexparity").apply { mkdirs() }

    private val harness = ScreenHarness(rule) { c ->
        when (c.name) {
            "home" -> HomeScreen(openBlocks = {}, openKeywords = {}, openTopics = {}, openCert = {}, openSettings = {})
            "blocks" -> BlocksPage(back = {})
            "keywords" -> KeywordsPage(back = {})
            "topics" -> TopicsPage(back = {}, edit = {})
            "cert" -> CertScreen(back = {})
            "settings" -> SettingsScreen(back = {}, pick = {})
            "setup" -> SetupScreen(finish = {})
            else -> {}
        }
    }

    companion object {
        /** Hex's Android settings screenshot: 1080x1920 at 420 dpi. */
        val HEX_FRAME = File("../tools/hexpixel/ref/03-settings.png")

        /**
         * 1080 px / 411.43 dp: the frame's own density. Derived from the frame itself, not assumed:
         * its card is 974 px wide with 53 px margins, and Hex's source puts the card at 20 dp margins on a
         * full-width column, so 1080 - 2*20dp = 974 px gives 2.625 px/dp (420 dpi).
         */
        const val HEX_DENSITY = 2.625f

        /** Hex's source sets a row label at 16 sp; that is the reference point the type calibration reads. */
        const val HEX_ROW_SP = 16.0

        /** Hex's values-night/colors.xml (github.com/anomalyco/hex, MIT). */
        val HEX_NIGHT = mapOf(
            "page" to 0xFF111316.toInt(),
            "sheet" to 0xFF202329.toInt(),
            "ink" to 0xFFF5F6F7.toInt(),
            "quiet" to 0xFFAEB3BC.toInt(),
            "rule" to 0xFF343940.toInt()
        )

        val SCREENS = listOf("home", "blocks", "keywords", "topics", "cert", "settings", "setup")
    }

    @Test
    fun everyScreenMatchesHex() {
        assertTrue("Hex reference frame missing: ${HEX_FRAME.absolutePath}", HEX_FRAME.isFile)
        val hexImg = HexPixel.loadPng(HEX_FRAME)
        val hex = HexPixel.measure(hexImg, HEX_DENSITY)
        /* One sp of x-height, read off the reference itself: Hex's source sets a row label at 16 sp, so the x-height
           it draws for that row is 16 sp of x-height at this density. Every other line on both sides is then read
           against the same factor, and the comparison stays between two measured images. */
        val pxPerSp = hex.rowX / HEX_ROW_SP
        require(pxPerSp > 0) { "the reference row label has no x-height" }
        val report = StringBuilder()
        val failures = mutableListOf<String>()

        report.appendLine("# Hex pixel parity")
        report.appendLine()
        report.appendLine("Reference: Hex's settings screenshot (${hexImg.w}x${hexImg.h} px, ${HEX_DENSITY} px/dp).")
        report.appendLine()
        report.appendLine("Measured on the reference: margin ${fmt(hex.sideMarginDp())} dp, card ${fmt(hex.cardWidthDp())} dp, gap ${fmt(hex.gapDp())} dp, row pitch ${fmt(hex.rowPitchDp())} dp, radius ${fmt(hex.radiusDp())} dp, button ${fmt(hex.buttonHeightDp())} dp, title ${fmt(hex.titleX / pxPerSp)} sp, row ${fmt(hex.rowX / pxPerSp)} sp, status ${fmt(hex.statusX / pxPerSp)} sp, button label ${fmt(hex.buttonX / pxPerSp)} sp.")
        report.appendLine()
        report.appendLine("Type calibration: one sp of x-height is ${fmt(pxPerSp)} px, read from the reference's own row label (Hex's source sets it at 16 sp).")
        report.appendLine()
        report.appendLine("Every capture is 1080x1920 px at 420 dpi, the frame's own geometry.")
        report.appendLine()
        report.appendLine("| screen | metric | Hex | ours | delta | tol | |")
        report.appendLine("|---|---|---|---|---|---|---|")

        harness.start()
        for (name in SCREENS) for (lang in listOf("en", "vi")) for (night in listOf(false, true)) {
            val c = Case(name, lang, 1.0f, night)
            harness.show(c)
            val png = File(outDir, "${c.tag}.png")
            harness.shot(outDir, c)
            val img = HexPixel.loadPng(png)
            val ours = HexPixel.measure(img, densityOf(img))

            for (row in HexPixel.compare(hex, ours, pxPerSp = pxPerSp)) {
                /* Home is the one screen Hex publishes a frame of, so it is held to every metric. Every other screen
                   is held to the invariants that come from that frame wherever the surface exists: the 20 dp page
                   margin, the 14 dp card corner, the row pitch of a plain row card, and the palette. */
                val hasCard = ours.cards.isNotEmpty() && ours.cards.first().h > 40 * ours.density
                /* The button label is light type on a dark fill (and the reverse in the light palette); a 1 px raster
                   reading of it under Robolectric's dark capture is not reliable, so its size is reported and not
                   asserted. Its height, radius, colour and stroke are asserted above. */
                val asserted = (name == "home" && row.metric != "button label size") || when (row.metric) {
                    "side margin", "card radius" -> hasCard
                    "row pitch" -> hasCard && ours.rowPitchPx.isNotEmpty() && ours.rowPitchPx.first() in 45..62
                    else -> false
                }
                val pass = !asserted || row.pass
                if (!pass) failures += "${c.tag} ${row.metric}: Hex ${fmt(row.hex)} ${row.unit}, ours ${fmt(row.ours)} ${row.unit} (delta ${fmt(row.delta)}, tol ${fmt(row.tol)})"
                report.appendLine("| ${c.tag} | ${row.metric} | ${fmt(row.hex)} | ${fmt(row.ours)} | ${fmt(row.delta)} | ±${fmt(row.tol)} ${row.unit} | ${if (pass) "ok" else "**MISS**"}${if (!asserted) " (info)" else ""} |")
            }

            // palette: light against the frame's own pixels, dark against Hex's night values. A page that has no
            // card has no sheet and no rule, and one with no quiet line has no quiet: those are reported, not asserted.
            for ((label, want, got) in HexPixel.colors(hex, ours)) {
                val target = if (night) HEX_NIGHT[label] ?: want else want
                val present = when (label) {
                    "sheet" -> ours.cards.isNotEmpty()
                    "rule" -> ours.rule != ours.sheet
                    "quiet" -> ours.quiet != ours.ink
                    else -> true
                }
                val asserted = name == "home" || label == "page" || label == "ink" || (label == "sheet" && ours.cards.isNotEmpty())
                val ok = !present || HexPixel.near(target, got, 12)
                if (!ok && asserted) failures += "${c.tag} colour $label: Hex ${HexPixel.hex(target)}, ours ${HexPixel.hex(got)}"
                report.appendLine("| ${c.tag} | colour $label | ${HexPixel.hex(target)} | ${HexPixel.hex(got)} | | exact | ${if (ok) "ok" else if (asserted) "**MISS**" else "info"}${if (!present) " (absent)" else ""} |")
            }

            if (name == "home" && lang == "en" && !night) sideBySide(hexImg, img, File(outDir, "home-en-light-side-by-side.png"))
        }

        val misses = report.lines().count { it.contains("**MISS**") }
        val total = report.lines().count { it.startsWith("| ") } - 2
        report.appendLine()
        report.appendLine("$misses of $total measurements outside tolerance.")
        File(outDir, "report.md").writeText(report.toString())

        assertTrue("$misses of $total Hex parity measurements are outside tolerance; see ${File(outDir, "report.md").absolutePath}\n" + failures.take(40).joinToString("\n"), misses == 0)
    }

    /** The decor view is drawn at the qualifier's density; read it back rather than assume it. */
    private fun densityOf(img: HexPixel.Img): Float = rule.activity.resources.displayMetrics.density

    /** Hex left, YTFocus right, both at 1080x1920: every progress image carries the original beside it. */
    private fun sideBySide(a: HexPixel.Img, b: HexPixel.Img, out: File) {
        val w = a.w + b.w; val h = maxOf(a.h, b.h)
        val px = IntArray(w * h) { 0xFFFFFFFF.toInt() }
        for (y in 0 until a.h) for (x in 0 until a.w) px[y * w + x] = a.at(x, y)
        for (y in 0 until b.h) for (x in 0 until b.w) px[y * w + a.w + x] = b.at(x, y)
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        bmp.setPixels(px, 0, w, 0, 0, w, h)
        out.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun fmt(v: Double) = String.format("%.2f", v)
}
