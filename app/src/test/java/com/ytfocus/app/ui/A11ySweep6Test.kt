package com.ytfocus.app.ui

import java.io.File
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

/** TalkBack reading of each screen (decorative glyphs hidden, images named or hidden on purpose) and WCAG ratios from the real colour constants, both themes. Source and resource scans. */
class A11ySweep6Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }
    private val res = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }
    private fun f(n: String) = File(ui, n).readText()

    private fun colors(d: String) = Regex("""<color name="(\w+)">#([0-9A-Fa-f]{6})</color>""").findAll(File(res, "$d/colors.xml").readText()).associate { it.groupValues[1] to it.groupValues[2].toInt(16) }
    private fun lum(c: Int): Double { fun ch(v: Int): Double { val s = v / 255.0; return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * ch(c shr 16 and 255) + 0.7152 * ch(c shr 8 and 255) + 0.0722 * ch(c and 255) }
    private fun ratio(a: Int, b: Int): Double { val (x, y) = lum(a) to lum(b); return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05) }

    @Test fun textRatiosAndIconRatiosFromRealColours() {
        var lowest = 99.0; var where = ""
        val bad = ArrayList<String>()
        for (d in listOf("values", "values-night")) { val c = colors(d)
            for (fg in listOf("ink", "quiet", "warn")) for (bg in listOf("page", "sheet", "key")) {
                val r = ratio(c.getValue(fg), c.getValue(bg)); if (r < lowest) { lowest = r; where = "$d text $fg on $bg" }
                if (r < 4.5) bad += "$d text $fg on $bg = ${"%.2f".format(r)}" }
            /* icons: the check (quiet) and the back arrow (ink) on page and card */
            for (fg in listOf("ink", "quiet")) for (bg in listOf("page", "sheet")) {
                val r = ratio(c.getValue(fg), c.getValue(bg)); println("ICON-RATIO $d $fg on $bg = ${"%.2f".format(r)}")
                if (r < 3.0) bad += "$d icon $fg on $bg = ${"%.2f".format(r)}" } }
        println("LOWEST-TEXT-RATIO ${"%.2f".format(lowest)} ($where)")
        assertTrue("below threshold: $bad", bad.isEmpty())
    }

    /* the "!" before the cert-needed line is a glyph: TalkBack would say "exclamation mark" before the sentence */
    @Test fun decorativeGlyphsAreHidden() {
        val h = f("HomeScreen.kt")
        assertTrue("'!' label is hidden from TalkBack", Regex("""Label\("!"[^\n]*clearAndSetSemantics""").containsMatchIn(h))
        assertTrue("check icon is decorative (null description)", h.contains("Image(painterResource(R.drawable.ic_check), null,"))
        assertTrue("back arrow has a description", f("Page.kt").contains("Image(painterResource(R.drawable.ic_back), stringResource(R.string.back_label)"))
    }

    /* choice rows (language, topic mode) say selected; switches come from toggleable(role = Switch), which TalkBack reads as On/Off */
    @Test fun choiceRowsAndSwitchesCarryState() {
        val a = f("HexAtoms.kt")
        assertTrue(a.contains("entrySelected(role, value)"))
        assertTrue(a.contains("role = Role.Switch"))
        assertTrue("headings: page title and Section caption", Regex("""Label\(title,[^\n]*\n?[^\n]*heading\(\)""").containsMatchIn(f("Page.kt")) && f("Page.kt").contains("semantics { heading() }"))
        assertTrue("delete is one tap with an Undo row (see A11ySweep7Test)", f("TopicsUi.kt").contains("R.string.topic_undo") && !f("TopicsUi.kt").contains("topic_delete_confirm"))
    }
}
