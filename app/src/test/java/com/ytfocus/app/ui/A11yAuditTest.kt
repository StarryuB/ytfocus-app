package com.ytfocus.app.ui

import java.io.File
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

/** Static a11y gates for the Compose UI: text contrast (WCAG AA 4.5:1) and 48 dp touch targets. */
class A11yAuditTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val res = File("src/main/res")
    private val ui = File("src/main/java/com/ytfocus/app/ui")

    private fun colors(): Map<String, Int> =
        Regex("""<color name="(\w+)">#([0-9A-Fa-f]{6})</color>""")
            .findAll(File(res, "values/colors.xml").readText())
            .associate { it.groupValues[1] to it.groupValues[2].toInt(16) }

    private fun lum(c: Int): Double {
        fun ch(v: Int): Double { val s = v / 255.0; return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * ch(c shr 16 and 255) + 0.7152 * ch(c shr 8 and 255) + 0.0722 * ch(c and 255)
    }
    private fun ratio(a: Int, b: Int): Double {
        val (x, y) = lum(a) to lum(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    @Test fun textColorsMeetAA() {
        val c = colors()
        val bad = mutableListOf<String>()
        for (fg in listOf("ink", "quiet", "warn")) for (bg in listOf("page", "sheet")) {
            val r = ratio(c.getValue(fg), c.getValue(bg))
            println("CONTRAST $fg on $bg = ${"%.2f".format(r)}")
            if (r < 4.5) bad += "$fg on $bg = ${"%.2f".format(r)}"
        }
        // button label: page colour on ink fill
        val r = ratio(c.getValue("page"), c.getValue("ink")); println("CONTRAST page on ink = ${"%.2f".format(r)}")
        if (r < 4.5) bad += "page on ink = $r"
        assertTrue("contrast below 4.5: $bad", bad.isEmpty())
    }

    /** Any clickable/toggleable chain whose own size is fixed below 48 dp is a too-small target. */
    @Test fun clickTargetsAtLeast48dp() {
        val bad = mutableListOf<String>(); var seen = 0
        ui.listFiles { f -> f.name.endsWith(".kt") }!!.forEach { f ->
            f.readLines().forEachIndexed { i, line ->
                if (Regex("""clickable\(|toggleable\(|selectable\(""").containsMatchIn(line)) {
                    seen++
                    Regex("""\.(?:size|height|width|requiredSize)\((\d+)\.dp""").findAll(line).forEach { m ->
                        if (m.groupValues[1].toInt() < 48 && !line.contains("heightIn(min = 48")) bad += "${f.name}:${i + 1} ${m.value}"
                    }
                }
            }
        }
        assertTrue("no clickable/toggleable/selectable line found (scan broken)", seen > 0)
        assertTrue("click targets under 48 dp: $bad", bad.isEmpty())
    }

    /** Fixed .height(N.dp) on a container that holds a text label clips at large font scale. */
    @Test fun noFixedHeightOnTextButtons() {
        val bad = mutableListOf<String>(); var seen = 0
        ui.listFiles { f -> f.name.endsWith(".kt") }!!.forEach { f ->
            f.readLines().forEachIndexed { i, line ->
                if (Regex("""\.height\(\d+\.dp\)""").containsMatchIn(line)) seen++
                if (Regex("""\.height\(\d+\.dp\)""").containsMatchIn(line) && line.contains("clickable").not()) {
                    val near = f.readLines().subList(maxOf(0, i - 4), minOf(i + 4, f.readLines().size)).joinToString(" ")
                    if (near.contains("clickable") && near.contains("BasicText")) bad += "${f.name}:${i + 1}"
                }
            }
        }
        assertTrue("no .height(N.dp) line found (scan broken)", seen > 0)
        assertTrue("fixed-height text buttons: $bad", bad.isEmpty())
    }
}
