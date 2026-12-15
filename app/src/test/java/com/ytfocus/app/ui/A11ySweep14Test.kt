package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Blocks switches named + group headings; every tappable has a >= 48 dp target. Source scans, no Compose run. */
class A11ySweep14Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val dir = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }
    private fun f(n: String) = File(dir, n).readText()

    @Test fun blocksSwitchesAreNamedWithTheirNote() {
        val h = f("HomeScreen.kt").substringAfter("fun BlocksPage")
        val call = h.substringAfter("Toggle(title, note").substringBefore("scope.launch")
        assertTrue("Blocks Toggle gets label= (shared Toggle label)", call.contains("label ="))
        assertTrue("label keeps the redirect note (contentDescription replaces child text)", call.contains("\$title. \$note"))
    }

    @Test fun groupCaptionsAreHeadings() {
        val p = f("Page.kt")
        assertTrue(Regex("""fun Section\([\s\S]{0,400}semantics \{ heading\(\) \}""").containsMatchIn(p))
        assertTrue("Blocks uses Section(blocks_group_*) captions", f("HomeScreen.kt").substringAfter("fun BlocksPage").contains("Section(stringResource(captionRes))"))
    }

    @Test fun everyTappableIs48dpHigh() {
        val tokens = f("HexTokens.kt")
        assertTrue("ButtonMinDp >= 48", Regex("""ButtonMinDp = (\d+)""").find(tokens)!!.groupValues[1].toInt() >= 48)
        var seen = 0
        dir.listFiles { x -> x.name.endsWith(".kt") }!!.forEach { file ->
            val lines = file.readLines()
            lines.forEachIndexed { i, l ->
                if (Regex("""\.(clickable|toggleable|selectable)\(""").containsMatchIn(l) && !l.trimStart().startsWith("import") && !l.trimStart().startsWith("/*") && !l.trimStart().startsWith("*")) {
                    seen++
                    val chain = lines.subList(maxOf(0, i - 3), minOf(lines.size, i + 3)).joinToString(" ")
                    val ok = Regex("""heightIn\(min = (48|HexTokens\.ButtonMinDp|HexTokens\.RowMinDp|HexTokens\.ToggleMinDp)""").containsMatchIn(chain) ||
                        Regex("""size\(48\.dp\)""").containsMatchIn(chain) || chain.contains("minimumInteractiveComponentSize")
                    assertTrue("${file.name}:${i + 1} tappable without a 48 dp minimum", ok)
                }
            }
        }
        assertTrue("scan found the tappables ($seen)", seen >= 6)
    }
}
