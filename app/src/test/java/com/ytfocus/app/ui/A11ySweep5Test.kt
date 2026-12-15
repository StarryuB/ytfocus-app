package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Large screens, landscape, foldables, font scale 2.0 on Home, Topics, Cert: max width, no cut text, no fixed row height. Source scans, no Compose run. */
class A11ySweep5Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }
    private val main = ui.resolve("../../../../..").canonicalFile
    private fun f(n: String) = File(ui, n).readText()

    @Test fun contentHasAMaxWidthAndEveryScreenUsesTheScaffold() {
        val m = Regex("""widthIn\(max = (\d+)\.dp\)""").find(f("Page.kt"))
        assertTrue("PageScaffold column needs widthIn(max)", m != null && m.groupValues[1].toInt() in 360..640)
        assertTrue(f("HomeScreen.kt").contains(Regex("""PageScaffold\(\s*"YTFocus"""")))
        assertTrue(f("TopicsUi.kt").contains("PageScaffold(") && f("CertScreen.kt").contains("PageScaffold("))
        assertTrue("no orientation lock", !File(main, "AndroidManifest.xml").readText().let { it.contains("screenOrientation") || it.contains("resizeableActivity=\"false\"") })
    }

    /* at font scale 2.0 a row's title and note must wrap, never end in an ellipsis; the one exception is the topics list name (Entry titleLines = 2): a typed name can be hundreds of glyphs and the full name stays on the topic edit page */
    @Test fun rowAndPageTextIsNotCapped() {
        val atoms = f("HexAtoms.kt")
        val rt = atoms.substring(atoms.indexOf("private fun RowScope.RowTitle"), atoms.indexOf("private fun RowScope.RowTitle") + 420)
        assertTrue("RowTitle title/note lines", Regex("""lines = titleLines""").findAll(rt).count() == 0 && Regex("""lines = noteLines""").findAll(rt).count() == 0)
        assertTrue("Action label", !Regex("""Label\(text, weight = FontWeight\.Medium, size = HexTokens\.ValueSp, lines = 2\)""").containsMatchIn(atoms))
        val page = f("Page.kt")
        assertTrue("page title", !page.contains("Label(title, size = 22, weight = FontWeight.SemiBold, lines = 2"))
        assertTrue("section caption", !page.contains("size = HexTokens.CaptionSp, muted = true, lines = 2"))
        assertTrue("Home status line", !Regex("""StatusLine\.OFF -> R\.string\.vpn_stopped \}\),[\s\S]{0,120}lines = 2""").containsMatchIn(f("HomeScreen.kt")))
    }

    /* a fixed dp height lets a big font overflow; only hairlines and the progress bar may have one */
    @Test fun noFixedRowHeights() {
        val bad = ArrayList<String>()
        for (n in listOf("HexAtoms.kt", "HomeScreen.kt", "TopicsUi.kt", "CertScreen.kt", "Page.kt"))
            File(ui, n).readLines().forEachIndexed { i, l ->
                Regex("""\.height\((\d+)\.dp\)""").findAll(l).forEach { if (it.groupValues[1].toInt() !in listOf(1, 4)) bad += "$n:${i + 1}" }
            }
        assertEquals("fixed heights: $bad", 0, bad.size)
    }
}
