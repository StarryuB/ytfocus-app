package com.ytfocus.app.ui

import java.io.File
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG contrast of both themes: text 4.5:1 (1.4.3) and the switch track and thumb 3:1 (1.4.11 non-text). */
class A11yNightContrastTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val res = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }

    private fun colors(dir: String): Map<String, Int> =
        Regex("""<color name="(\w+)">#([0-9A-Fa-f]{6})</color>""")
            .findAll(File(res, "$dir/colors.xml").readText())
            .associate { it.groupValues[1] to it.groupValues[2].toInt(16) }

    private fun lum(c: Int): Double {
        fun ch(v: Int): Double { val s = v / 255.0; return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * ch(c shr 16 and 255) + 0.7152 * ch(c shr 8 and 255) + 0.0722 * ch(c and 255)
    }
    private fun ratio(a: Int, b: Int): Double {
        val (x, y) = lum(a) to lum(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    @Test fun textContrastInBothThemes() {
        val bad = mutableListOf<String>()
        for (dir in listOf("values", "values-night")) {
            val c = colors(dir)
            for (fg in listOf("ink", "quiet", "warn")) for (bg in listOf("page", "sheet")) {
                val r = ratio(c.getValue(fg), c.getValue(bg))
                println("CONTRAST-THEME $dir $fg on $bg = ${"%.2f".format(r)}")
                if (r < 4.5) bad += "$dir $fg on $bg = ${"%.2f".format(r)}"
            }
            val r = ratio(c.getValue("page"), c.getValue("ink")); println("CONTRAST-THEME $dir page on ink = ${"%.2f".format(r)}")
            if (r < 4.5) bad += "$dir page on ink = ${"%.2f".format(r)}"
        }
        assertTrue("text contrast below 4.5: $bad", bad.isEmpty())
    }

    /** Off switch: the track (colour "modifier") must stand out from the card ("sheet") and page, and the thumb ("key") from the track. */
    @Test fun switchOffStateNonTextContrast() {
        val bad = mutableListOf<String>()
        for (dir in listOf("values", "values-night")) {
            val c = colors(dir)
            // off switch: the 1.5dp outline ("quiet") must stand out from the card and page, the thumb ("quiet") from the track ("modifier")
            for (bg in listOf("sheet", "page")) {
                val r = ratio(c.getValue("quiet"), c.getValue(bg))
                println("CONTRAST-NONTEXT $dir off-outline on $bg = ${"%.2f".format(r)}")
                if (r < 3.0) bad += "$dir off-outline(quiet) on $bg = ${"%.2f".format(r)}"
            }
            val t = ratio(c.getValue("quiet"), c.getValue("modifier"))
            println("CONTRAST-NONTEXT $dir off-thumb on track = ${"%.2f".format(t)}")
            if (t < 3.0) bad += "$dir off-thumb(quiet) on track = ${"%.2f".format(t)}"
            // on state: track "ink" on the card, thumb "page" on the track
            val on = ratio(c.getValue("ink"), c.getValue("sheet")); val th = ratio(c.getValue("page"), c.getValue("ink"))
            println("CONTRAST-NONTEXT $dir on-track on sheet = ${"%.2f".format(on)} on-thumb on track = ${"%.2f".format(th)}")
            if (on < 3.0) bad += "$dir on-track on sheet = ${"%.2f".format(on)}"
            if (th < 3.0) bad += "$dir on-thumb on track = ${"%.2f".format(th)}"
        }
        assertTrue("switch non-text contrast below 3:1: $bad", bad.isEmpty())
    }
}
