package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Keyword typing warnings are announced (polite live region), in the Keywords page and in the topic editor. Source scans, no Compose run. */
class A11ySweep10Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }
    private fun f(n: String) = File(ui, n).readText()

    @Test fun keywordWarningsAreOnePoliteLiveRegion() {
        val t = f("TopicsUi.kt")
        val body = t.substring(t.indexOf("internal fun KeywordWarnings("))
        assertTrue("warnings sit in a Column with a polite live region",
            Regex("""Column\(Modifier\.fillMaxWidth\(\)\.semantics \{ liveRegion = LiveRegionMode\.Polite \}\) \{[\s\S]{0,2200}KeywordLint\.Issue\.DOUBLE_MARKER""").containsMatchIn(body))
        assertTrue("both the over-limit line and every lint line are inside it", body.indexOf("Column(Modifier.fillMaxWidth().semantics") < body.indexOf("kw_truncated"))
    }

    @Test fun keywordsPageStillAnnouncesOverLimitAndUsesWarnings() {
        val h = f("HomeScreen.kt")
        assertTrue(h.contains("KeywordWarnings(kwText, max = 1, includeOver = false)"))
        assertTrue(Regex("""kw_truncated[^\n]*liveRegion = androidx\.compose\.ui\.semantics\.LiveRegionMode\.Polite""").containsMatchIn(h))
    }
}
