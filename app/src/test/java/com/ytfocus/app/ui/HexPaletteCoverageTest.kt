package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Dark parity: every colour the UI uses has a light and a night value; no literal Color(0x..) in ui; button text (page on ink) and toggle knob pass AA/3:1 in both palettes. */
class HexPaletteCoverageTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun names(dir: String) = Regex("""<color name="([a-z_]+)">#([0-9A-Fa-f]{6})""").findAll(File("src/main/res/$dir/colors.xml").readText()).associate { it.groupValues[1] to it.groupValues[2] }
    private val ui = File("src/main/java/com/ytfocus/app/ui").listFiles { f -> f.name.endsWith(".kt") }!!

    @Test fun everyUsedColourHasLightAndNight() {
        val light = names("values"); val night = names("values-night")
        val used = ui.flatMap { f -> Regex("""R\.color\.([a-z_]+)""").findAll(f.readText()).map { it.groupValues[1] }.toList() }.toSet()
        assertTrue("no R.color use found in ui (scan broken)", used.isNotEmpty())
        for (u in used) { assertTrue("light $u", u in light); assertTrue("night $u", u in night) }
        assertEquals(light.keys, night.keys)
    }

    @Test fun noLiteralColoursInUi() {
        val bad = ui.filter { Regex("""Color\(0x""").containsMatchIn(it.readText()) }.map { it.name }
        assertTrue("Color(0x regex must match a sample and ui must have sources (scan broken)", ui.isNotEmpty() && Regex("""Color\(0x""").containsMatchIn("Color(0xFF112233)"))
        assertTrue("literal colours in $bad", bad.isEmpty())
    }

    private fun lum(h: String): Double {
        fun ch(x: Int): Double { val s = x / 255.0; return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4) }
        return 0.2126 * ch(h.substring(0, 2).toInt(16)) + 0.7152 * ch(h.substring(2, 4).toInt(16)) + 0.0722 * ch(h.substring(4, 6).toInt(16))
    }
    private fun ratio(a: String, b: String): Double { val x = lum(a); val y = lum(b); return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05) }

    @Test fun buttonTextAndKnobContrast() {
        for (d in listOf("values", "values-night")) {
            val c = names(d)
            assertTrue("$d page on ink", ratio(c.getValue("page"), c.getValue("ink")) >= 4.5)
            assertTrue("$d quiet knob on modifier", ratio(c.getValue("quiet"), c.getValue("modifier")) >= 3.0)
        }
    }
}
