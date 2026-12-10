package com.ytfocus.app.ui

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * lane/ui-perf. Settings.xFlow(ctx) builds a NEW Flow on every call. collectAsState(flow) restarts its collection when the flow instance changes,
 * so calling it unremembered in a composable re-subscribed (and, for topics, re-parsed the stored JSON) on every recomposition, and Home recomposes
 * whenever a counter changes while the filter runs (the 5 s tick alone does not: equal state does not invalidate). The flow must be remembered. RED: the call sites are unremembered. NOT RUN (no gradle by instruction).
 */
class FlowRememberedTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val root = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }

    @Test fun settingsFlowsAreRememberedBeforeCollecting() {
        val bad = mutableListOf<String>()
        var seen = 0
        for (f in root.listFiles { x -> x.name.endsWith(".kt") }!!) for ((i, l) in f.readLines().withIndex()) {
            if (Regex("""Settings\.\w+Flow\(ctx\)\.collectAsState""").containsMatchIn(l)) bad += "${f.name}:${i + 1}"
            if (Regex("""remember\(ctx\) \{ Settings\.\w+Flow\(ctx\) \}\.collectAsState""").containsMatchIn(l)) seen++
        }
        assertTrue("unremembered Settings flow: $bad", bad.isEmpty())
        assertTrue("expected the 7 call sites to be remembered, found $seen", seen >= 7)
    }

    @Test fun keywordTextIsNotRebuiltOnEveryRecomposition() {
        val s = File(root, "HomeScreen.kt").readText()
        assertTrue(s.contains("val kwText = remember(rawKw, keywords) {"))
    }
}
