package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/**
 * lane/fuzz-ytf. PageInjector.build() fills __YTF_SELECTORS__ first and __YTF_CONFIG__ second with String.replace, so a selector
 * that contains the text __YTF_CONFIG__ (allowed by selectorOk) gets the config JSON pasted into the middle of the selectors
 * string literal: the quotes in it end the JS string and injection.js no longer parses. SYNTHETIC list. Written, NOT yet run.
 */
class FilterPlaceholderTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val bundled = File("../filters/filters.json").readText()
    private fun withExtraSelector(sel: String): String {
        val o = JSONObject(bundled)
        o.getJSONObject("selectors").getJSONArray("title").put(sel)
        return o.toString()
    }
    @Test fun controlListParses() { assertNotNull(FilterList.parse(withExtraSelector("[data-x=\"ok\"]"))) }
    @Test fun selectorWithConfigPlaceholderIsRejected() {
        assertNull(FilterList.parse(withExtraSelector("[data-x=\"__YTF_CONFIG__\"]")))
        assertNull(FilterList.parse(withExtraSelector("[data-x=\"__YTF_SELECTORS__\"]")))
    }
}
