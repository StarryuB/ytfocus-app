package com.ytfocus.app.inject

import java.io.File
import java.util.zip.GZIPInputStream
import org.junit.Assert.*
import org.junit.Test

/**
 * lane/shelf-json-parity. "Hide irrelevant search results" (hideInaptShelves) judged shelfRenderer headers in the JSON layer, and injection.js
 * hides shelves by header on /results, but its selector list has no grid-shelf-view-model, so the Shorts shelf "Latest from <channel>" of the real
 * mobile search page (tests/dom-regression/fixtures/m-search.html.gz: gridShelfViewModel.header.sectionHeaderViewModel.headline.content, 40 shorts)
 * was kept by both layers. The JSON layer now applies the same INAPT_SHELF rule to that header text. A grid shelf without a header is untouched.
 * RED: the real shelf stays with the option on. NOT RUN (no gradle).
 */
class GridShelfInaptTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()

    private fun realPage(): String {
        val f = File("../tests/dom-regression/fixtures/m-search.html.gz")
        assertTrue("fixture is in the repo: ${f.absolutePath}", f.exists())
        return GZIPInputStream(f.inputStream()).readBytes().toString(Charsets.UTF_8)
    }
    private fun filtered(html: String, cfg: Config): String {
        FilterConfig.update(cfg)
        var out = ""
        EmbeddedJson.rewriteVar(html, "ytInitialData") { out = JsonFilter.processInitialData(it); out }
        return out
    }
    private fun count(s: String, t: String) = s.split(t).size - 1

    @Test fun realLatestFromShelfIsDroppedWhenTheOptionIsOn() {
        val out = filtered(realPage(), Config(hideShorts = false, hideInaptShelves = true))
        val all = count(filtered(realPage(), Config(hideShorts = false, hideInaptShelves = false)), "\"gridShelfViewModel\"")   /* the fixture's own total, not a hard-coded one */
        assertEquals(0, count(out, "Latest from Lofi Girl"))
        assertEquals("exactly the one headed shelf goes, the headerless grid shelves stay", all - 1, count(out, "\"gridShelfViewModel\""))
        assertTrue("fixture has the headed shelf and at least two headerless ones", all >= 3)
    }
    @Test fun realShelfStaysWhenTheOptionIsOff() {
        val out = filtered(realPage(), Config(hideShorts = false, hideInaptShelves = false))
        assertEquals(1, count(out, "Latest from Lofi Girl"))
        assertTrue("every grid shelf stays: ${count(out, "\"gridShelfViewModel\"")}", count(out, "\"gridShelfViewModel\"") >= 3)
    }
    @Test fun headerRuleIsTheSameListAsTheDomOne() {
        fun grid(h: String) = """{"contents":[{"gridShelfViewModel":{"contents":[{"shortsLockupViewModel":{"overlayMetadata":{"primaryText":{"content":"x"}}}}],"header":{"sectionHeaderViewModel":{"headline":{"content":"$h"}}}}},{"videoWithContextRenderer":{"title":{"runs":[{"text":"ok"}]}}}]}"""
        FilterConfig.update(Config(hideShorts = false, hideInaptShelves = true))
        for (h in listOf("Latest from Foo", "Latest Shorts from Foo", "Shop from Shorts", "Moi nhat tu Foo"))
            assertFalse(h, JsonFilter.process(grid(h)).contains("gridShelfViewModel"))
        for (h in listOf("Shorts", "Videos for you", "Playlists"))
            assertTrue(h, JsonFilter.process(grid(h)).contains("gridShelfViewModel"))
    }
}
