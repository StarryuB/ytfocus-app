package com.ytfocus.app.ui

import java.io.File
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Touch targets (48 dp) and note-text contrast (WCAG AA 4.5:1) on Home, Status, Topics, Cert. Source and resource scans, no Compose run. */
class A11ySweep3Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }
    private val res = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }

    /* every clickable/toggleable gets a 48 dp minimum in the same modifier chain (this line or the next 3) */
    @Test fun everyTapTargetIsAtLeast48dp() {
        val bad = ArrayList<String>()
        for (n in listOf("HexAtoms.kt", "HomeScreen.kt", "TopicsUi.kt", "CertScreen.kt", "Page.kt")) {
            val lines = File(ui, n).readLines()
            lines.forEachIndexed { i, l ->
                if (Regex("""\.(clickable|toggleable|selectable)\(""").containsMatchIn(l)) {
                    val w = lines.subList(i, minOf(i + 4, lines.size)).joinToString(" ")
                    val ok = Regex("""heightIn\(min = (48|HexTokens\.ButtonMinDp|HexTokens\.RowMinDp|HexTokens\.ToggleMinDp)""").containsMatchIn(w) || Regex("""size\(48\.dp\)""").containsMatchIn(lines.subList(maxOf(i - 1, 0), i + 1).joinToString(" "))
                    if (!ok) bad += "$n:${i + 1}"
                }
            }
        }
        assertEquals("tap targets without 48 dp: $bad", 0, bad.size)
    }

    @Test fun noteTextTokensMeetAA() {
        fun colors(d: String) = Regex("""<color name="(\w+)">#([0-9A-Fa-f]{6})</color>""").findAll(File(res, "$d/colors.xml").readText()).associate { it.groupValues[1] to it.groupValues[2].toInt(16) }
        fun lum(c: Int): Double { fun ch(v: Int): Double { val s = v / 255.0; return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4) }
            return 0.2126 * ch(c shr 16 and 255) + 0.7152 * ch(c shr 8 and 255) + 0.0722 * ch(c and 255) }
        fun ratio(a: Int, b: Int): Double { val (x, y) = lum(a) to lum(b); return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05) }
        assertEquals(13, HexTokens.NoteSp)
        val bad = ArrayList<String>()
        for (d in listOf("values", "values-night")) { val c = colors(d)
            for (fg in listOf("quiet", "warn", "ink")) for (bg in listOf("page", "sheet", "key")) {
                val r = ratio(c.getValue(fg), c.getValue(bg)); println("NOTE-CONTRAST $d $fg on $bg = ${"%.2f".format(r)}")
                if (r < 4.5) bad += "$d $fg on $bg = ${"%.2f".format(r)}" } }
        assertTrue("below 4.5: $bad", bad.isEmpty())
    }
}
