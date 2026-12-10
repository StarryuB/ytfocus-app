package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** rc-1.39 review items H3, H4, H7, H9 (static source/resource checks). */
class HexReviewTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = File("src/main/java/com/ytfocus/app/ui")
    private fun src(n: String) = File(ui, n).readText()
    private fun str(dir: String) = File("src/main/res/$dir/strings.xml").readText()

    /** H3: no hard-coded 12/13 sp note sizes; they come from HexTokens.NoteSp. */
    @Test fun noHardcodedNoteSizes() {
        val bad = ui.listFiles { f -> f.name.endsWith(".kt") }!!.flatMap { f ->
            f.readLines().mapIndexedNotNull { i, l ->
                if (Regex("""size = 1[23],""").containsMatchIn(l) || Regex("""fontSize = 1[23]\.sp""").containsMatchIn(l)) "${f.name}:${i + 1}" else null
            }
        }
        assertTrue("note-size regexes must match samples and ui must have sources (scan broken)", Regex("""size = 1[23],""").containsMatchIn("size = 12,") && Regex("""fontSize = 1[23]\.sp""").containsMatchIn("fontSize = 13.sp") && !ui.listFiles { f -> f.name.endsWith(".kt") }.isNullOrEmpty())
        assertTrue("hard-coded note size at $bad", bad.isEmpty())
    }

    @Test fun keywordWarningUsesTokens() {
        val t = src("TopicsUi.kt")
        assertTrue(t.contains("fontSize = HexTokens.NoteSp.sp"))
        assertTrue(t.contains("lineHeight = (HexTokens.NoteSp + HexTokens.LineExtraSp).sp"))
    }

    /** H4 (Hex 16 sp, line height size+5): both text boxes use InputSp. */
    @Test fun inputBoxesMatch() {
        for (n in listOf("HomeScreen.kt", "TopicsUi.kt")) {
            val l = src(n).lines().filter { it.contains("textStyle = TextStyle(") }
            assertTrue("$n has no textStyle", l.isNotEmpty())
            l.forEach { assertTrue("$n: $it", it.contains("fontSize = HexTokens.InputSp.sp, lineHeight = (HexTokens.InputSp + HexTokens.LineExtraSp).sp")) }
        }
    }

    /** H7: no dead light-colour constants; dark system theme gets a dark scheme. */
    @Test fun themeNoDeadColours() {
        val t = src("Theme.kt")
        for (n in listOf("Page", "Sheet", "Ink", "Quiet", "Rule", "Modifier_", "Key"))
            assertFalse("dead constant $n", Regex("""^val $n = Color\(""", RegexOption.MULTILINE).containsMatchIn(t))
        assertTrue(t.contains("isSystemInDarkTheme()"))
        assertTrue(t.contains("darkColorScheme("))
    }

    /** H9: back icon description is plain text, no glyph. */
    @Test fun backLabelHasNoGlyph() {
        assertEquals("Back", Regex("""name="back_label">(.*?)<""").find(str("values"))!!.groupValues[1])
        Regex("""name="back_label">(.*?)<""").find(str("values-vi"))!!.groupValues[1].let { assertTrue("vi back_label is plain text, no glyph: $it", it.isNotBlank() && it.all { c -> c.isLetter() || c == ' ' }) }
    }
}
