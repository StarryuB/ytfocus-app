package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * lane/keyword-cc-bidi (main's design, 2026-12-08). The "no control characters" rule of a signed list also refuses line/paragraph separators (U+2028/2029) and bidi controls
 * (U+202A-202E, U+2066-2069), which no keyword, id, selector or css needs. It must NOT refuse Cf in general (ZWSP, ZWJ, ZWNJ, LRM/RLM, BOM-inside, soft hyphen) or Mn (combining marks):
 * Vietnamese NFD and emoji sequences use them. NOT run here (no JVM on the rig).
 */
class FilterCcBidiTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val refused = (listOf(0x2028, 0x2029) + (0x202A..0x202E) + (0x2066..0x2069) + listOf(0x00, 0x07, 0x1F, 0x7F, 0x80, 0x9F)).map { it.toChar() }
    private val allowed = listOf('\u200B', '\u200C', '\u200D', '\u200E', '\u200F', '\u00AD', '\u2060', '\uFEFF', '\u0301', '\u0323', '\u064B', '\uFE0F')
    private val bundled get() = File("../filters/filters.json").readText()

    private fun withKeyword(k: String): String {
        val o = JSONObject(bundled)
        val p = o.getJSONArray("presets").getJSONObject(0)
        p.put("keywords", JSONArray().put(k))
        return o.toString()
    }

    @Test fun strOkRefusesSeparatorsAndBidiControls() {
        for (c in refused) assertFalse("U+%04X must be refused".format(c.code), FilterList.strOk("a${c}b"))
        for (c in refused) assertFalse("U+%04X must be refused even where css allows whitespace".format(c.code), FilterList.strOk("a${c}b", true) && c.code >= 0x2028)
    }
    @Test fun strOkKeepsFormatAndMarkCharacters() {
        for (c in allowed) assertTrue("U+%04X must stay allowed".format(c.code), FilterList.strOk("a${c}b"))
        assertTrue(FilterList.strOk("\uD83D\uDC68\u200D\uD83D\uDC69"))
        assertTrue(FilterList.strOk("a\u0111\u00e3 e\u0309"))
    }
    @Test fun cssStillMayCarryTabAndNewlines_pin() { assertTrue(FilterList.strOk("a{}\n\t\r", true)); assertFalse(FilterList.strOk("a\n")) }
    @Test fun aSignedListWithABidiOrSeparatorKeywordIsRejectedAsAWhole() {
        assertNotNull("control group: plain keyword parses", FilterList.parse(withKeyword("lofi")))
        for (c in refused) assertNull("keyword with U+%04X".format(c.code), FilterList.parse(withKeyword("lo${c}fi")))
    }
    @Test fun aListWithZwjZwnjAndCombiningMarksInKeywordsParses() {
        for (c in allowed) { if (c == '\uFEFF') continue; assertNotNull("keyword with U+%04X".format(c.code), FilterList.parse(withKeyword("lo${c}fi"))) }
    }
    @Test fun aSelectorOrPresetIdWithABidiControlIsRejected() {
        val o = JSONObject(bundled); o.getJSONObject("selectors").getJSONArray("title").put("h3\u202E")
        assertNull(FilterList.parse(o.toString()))
        val o2 = JSONObject(bundled); o2.getJSONArray("presets").getJSONObject(0).put("id", "x\u2066y")
        assertNull(FilterList.parse(o2.toString()))
    }
}
