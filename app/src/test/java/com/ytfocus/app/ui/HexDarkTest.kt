package com.ytfocus.app.ui

import java.io.File
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Dark palette parity with anomalyco/hex values-night/colors.xml, plus WCAG AA on it. */
class HexDarkTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val night = File("src/main/res/values-night/colors.xml").readText()
    private fun c(name: String): String =
        Regex("""<color name="$name">#([0-9A-Fa-f]{6})</color>""").find(night)!!.groupValues[1].uppercase()
    private fun lum(h: String): Double {
        val v = h.toInt(16)
        fun ch(x: Int): Double { val s = x / 255.0; return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * ch(v shr 16 and 255) + 0.7152 * ch(v shr 8 and 255) + 0.0722 * ch(v and 255)
    }
    private fun ratio(a: String, b: String): Double {
        val (x, y) = lum(a) to lum(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    @Test fun page() = assertEquals("111316", c("page"))
    @Test fun sheet() = assertEquals("202329", c("sheet"))
    @Test fun ink() = assertEquals("F5F6F7", c("ink"))
    @Test fun quiet() = assertEquals("AEB3BC", c("quiet"))
    @Test fun rule() = assertEquals("343940", c("rule"))
    @Test fun modifier() = assertEquals("434952", c("modifier"))
    @Test fun keyIsDarkKnobNotInk() = assertEquals("32363D", c("key"))
    @Test fun warnKept() = assertEquals("E0A060", c("warn"))

    @Test fun aaOnPageAndSheet() {
        val bad = mutableListOf<String>()
        for (fg in listOf("ink", "quiet", "warn")) for (bg in listOf("page", "sheet")) {
            val r = ratio(c(fg), c(bg)); if (r < 4.5) bad += "$fg/$bg=%.2f".format(r)
        }
        val r = ratio(c("page"), c("ink")); if (r < 4.5) bad += "page/ink=%.2f".format(r)
        assertTrue("below 4.5: $bad", bad.isEmpty())
    }
}
