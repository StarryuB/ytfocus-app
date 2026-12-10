package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/**
 * lane/fuzz-ytf. walk() depth limit (200 levels). SYNTHETIC input, NOT run (gradle paused).
 * RED: JsonFilter.processChecked / JsonFilter.depthSkips do not exist yet, so this file does not compile until the fix commit.
 * A deeper tree is returned UNTOUCHED and processChecked(...).filtered == false (the caller must not count it as a filtered JSON).
 */
class JsonDepthTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun cfg() = FilterConfig.update(Config(keywords = listOf("badword")))
    private fun vr(t: String) = """{"videoRenderer":{"title":{"simpleText":"$t"}}}"""
    private fun nested(d: Int) = "{\"w\":".repeat(d) + """{"contents":[${vr("badword")},${vr("ok")}]}""" + "}".repeat(d)

    @Test fun depthJustUnderTheLimitStillFiltersAndCounts() {
        cfg()
        val r = JsonFilter.processChecked(nested(150))
        assertFalse(r.text.contains("badword")); assertTrue(r.text.contains("\"ok\"")); assertTrue(r.filtered)
    }
    @Test fun depthOverTheLimitFailsOpenAndIsMarked() {
        cfg()
        val s = nested(250)
        val before = JsonFilter.depthSkips()
        val r = JsonFilter.processChecked(s)
        assertSame(s, r.text)
        assertFalse("must not count as a filtered JSON", r.filtered)
        assertEquals(before + 1, JsonFilter.depthSkips())
    }
    @Test fun processStillReturnsTheTextForADeepTree() {
        cfg()
        val s = nested(5000)
        assertSame(s, JsonFilter.process(s))
    }
    @Test fun deepArraysCountToo() {
        cfg()
        val s = "{\"a\":" + "[".repeat(300) + "]".repeat(300) + "}"
        assertFalse(JsonFilter.processChecked(s).filtered)
    }
    @Test fun anOrdinaryDocumentIsFilteredTrue() {
        cfg()
        assertTrue(JsonFilter.processChecked("""{"contents":[${vr("badword")}]}""").filtered)
    }

    @Test fun initialDataTooDeepIsMarkedAndKeepsItsText() {
        cfg()
        FilterConfig.update(Config(keywords = listOf("badword")))
        val s = nested(250)
        val before = JsonFilter.depthSkips()
        val r = JsonFilter.processInitialDataChecked(s)
        assertEquals(s, r.text); assertFalse(r.filtered); assertEquals(before + 1, JsonFilter.depthSkips())
    }
    @Test fun initialDataNormalStillFiltersAndProcessInitialDataAgrees() {
        cfg()
        val s = nested(20)
        val r = JsonFilter.processInitialDataChecked(s)
        assertTrue(r.filtered); assertFalse(r.text.contains("badword"))
        assertEquals(r.text, JsonFilter.processInitialData(s))
    }
}
