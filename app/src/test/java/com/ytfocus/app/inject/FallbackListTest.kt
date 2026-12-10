package com.ytfocus.app.inject

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NOT COMPILED, NOT RUN. If the bundled filters.json cannot be parsed (a damaged install) and no cached list exists, Filters.current stays the empty fallback (version 0, selectors "{}"). The proxy still injects the bundled
 * injection.css (a separate asset), but the selector-driven script has no selectors, and Home said nothing: its filter row looked only at a REJECTED download or 14 days without a refresh.
 * Home's existing filter-list row must also show while the active list is that empty fallback after init; a good download replaces it and clears the row.
 */
class FallbackListTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun strip(p: String) = File(p).readText().replace(Regex("\\s+"), "")

    @Test fun theActiveListKnowsItIsTheEmptyFallbackOnceInitRan() {
        val s = strip("src/main/java/com/ytfocus/app/inject/FilterList.kt")
        assertTrue(s.contains("funemptyAfterInit():Boolean=initDone&&current.version<=0"))
        assertTrue(s.substringAfter("current=FilterList.effective(base,if(resetGuard.stillValid(gen))cachedelses.loadList())").take(40).startsWith("initDone=true"))
    }

    @Test fun homesFilterRowCountsIt() {
        val s = strip("src/main/java/com/ytfocus/app/ui/HomeAttention.kt")
        assertTrue(s.substringAfter("internalfunfiltersProblem(").take(500).contains("Filters.emptyAfterInit()"))
    }
}
