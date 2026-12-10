package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class EffectiveSelectorsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val real = File("../filters/filters.json").readText()
    private val bundled = FilterList.parse(real)!!
    @Test fun versionZeroUsesBundledSelectorsNotEmptyObject() {
        val fresh = FilterList(0, "", "{}", emptyList())
        val s = Filters.effectiveSelectors(fresh, bundled.selectorsJson)
        assertNotEquals("{}", s)
        assertTrue(s.contains("\"title\""))
        assertTrue(s.contains("\"containers\""))
    }
    @Test fun loadedListWins() {
        val l = FilterList(7, "", "{\"title\":[\"x\"]}", emptyList())
        assertEquals(l.selectorsJson, Filters.effectiveSelectors(l, bundled.selectorsJson))
    }
    @Test fun noBundledKeepsWhatWeHave() {
        val fresh = FilterList(0, "", "{}", emptyList())
        assertEquals("{}", Filters.effectiveSelectors(fresh, null))
    }
    @Test fun shippedSelectorsCoverEveryGroupInjectionJsReads() {
        val js = File("src/main/assets/injection.js").readText()
        val keys = Regex("sel(?:List|Join)\\('(\\w+)'\\)").findAll(js).map { it.groupValues[1] }.toSet()
        assertTrue(keys.isNotEmpty())
        /* groups that injection.js has a built-in default for may be absent from the list */
        for (k in keys - setOf("shortsTitle")) assertTrue("group $k missing/empty in shipped list", Regex("\"$k\"\\s*:\\s*\\[\\s*\"").containsMatchIn(bundled.selectorsJson))
    }
}
