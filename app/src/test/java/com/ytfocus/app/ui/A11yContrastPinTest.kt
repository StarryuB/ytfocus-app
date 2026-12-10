package com.ytfocus.app.ui

import java.io.File
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins found by the contrast review (values computed from the hex in colors.xml): text is only ever drawn in ink, quiet, warn or page
 * (page on the ink button); the keyboard focus ring (Theme.kt passes ink) is a non-text indicator and needs 3:1 against page and sheet in both themes.
 * Measured: ring 16.50/15.24 light, 17.20/14.55 dark; every text pair on page and sheet at least 5.57. Disabled switch (alpha 0.5) is exempt
 * (inactive component) and documented: ink 3.22/4.67, quiet 2.13/2.94 on sheet.
 */
class A11yContrastPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val res = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }
    private val ui = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }

    private fun colors(dir: String): Map<String, Int> =
        Regex("""<color name="(\w+)">#([0-9A-Fa-f]{6})</color>""").findAll(File(res, "$dir/colors.xml").readText())
            .associate { it.groupValues[1] to it.groupValues[2].toInt(16) }
    private fun lum(c: Int): Double {
        fun ch(v: Int): Double { val s = v / 255.0; return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * ch(c shr 16 and 255) + 0.7152 * ch(c shr 8 and 255) + 0.0722 * ch(c and 255)
    }
    private fun ratio(a: Int, b: Int): Double { val x = lum(a); val y = lum(b); return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05) }

    @Test fun focusRingIsInkAndHasThreeToOne() {
        assertTrue("Theme.kt must pass ink to the focus ring", File(ui, "Theme.kt").readText().contains("FocusRingIndication(ink)"))
        val bad = mutableListOf<String>()
        for (dir in listOf("values", "values-night")) {
            val c = colors(dir)
            for (bg in listOf("page", "sheet")) { val r = ratio(c.getValue("ink"), c.getValue(bg)); if (r < 3.0) bad += "$dir ring on $bg = $r" }
        }
        assertTrue("focus ring below 3:1: $bad", bad.isEmpty())
    }

    @Test fun textColoursAreOnlyTheCheckedOnes() {
        val allowed = setOf("ink", "quiet", "warn", "page")
        val used = mutableSetOf<String>()
        for (f in ui.listFiles { it.extension == "kt" }!!) for (l in f.readLines()) {
            if (l.trimStart().startsWith("import") || l.trimStart().startsWith("/*") || l.trimStart().startsWith("*")) continue
            Regex("""color = colorResource\(R\.color\.(\w+)\)""").findAll(l).forEach { used += it.groupValues[1] }
        }
        assertTrue("scan broken: no text colour found", used.isNotEmpty())
        assertTrue("text drawn in an unchecked colour: ${used - allowed}", (used - allowed).isEmpty())
    }

    @Test fun warnOnPageAndSheetKeepsFiveToOne() {
        for (dir in listOf("values", "values-night")) {
            val c = colors(dir)
            for (bg in listOf("page", "sheet")) assertTrue("$dir warn on $bg", ratio(c.getValue("warn"), c.getValue(bg)) >= 5.0)
        }
        assertEquals(setOf("page", "sheet", "ink", "warn", "quiet", "rule", "modifier", "key"), colors("values").keys.intersect(setOf("page", "sheet", "ink", "warn", "quiet", "rule", "modifier", "key")))
    }
}
