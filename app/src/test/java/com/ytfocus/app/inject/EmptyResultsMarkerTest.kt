package com.ytfocus.app.inject

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * lane/empty-results-notice. RED, NOT COMPILED, NOT RUN: no JVM. The initial document marks how many items the filter cut: top-level "ytfRemoved" in ytInitialData,
 * which injection.js reads (tests/dom-regression/empty-results-rm-test.mjs). Behaviour pinned here by running the real code, plus a source pin for the marker name.
 */
class EmptyResultsMarkerTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun video(t: String) = """{"videoRenderer":{"title":{"runs":[{"text":"$t"}]}}}"""
    private fun doc(vararg t: String) = """{"contents":{"items":[${t.joinToString(",") { video(it) }}]}}"""
    @Test fun initialDataGetsTheCutCountWhenSomethingWasCut() {
        FilterConfig.update(Config(showKeywords = listOf("zzqqxx")))
        val o = JsonFilter.processInitialDataChecked(doc("cooking", "piano", "vlog"))
        assertTrue(o.text, org.json.JSONObject(o.text).optInt("ytfRemoved", -1) == 3)
    }
    @Test fun noMarkerWhenNothingWasCut() {
        FilterConfig.update(Config(showKeywords = listOf("cooking")))
        val o = JsonFilter.processInitialDataChecked(doc("cooking tips"))
        assertFalse(o.text.contains("ytfRemoved"))
    }
    @Test fun aContinuationResponseIsNotMarked() {
        FilterConfig.update(Config(showKeywords = listOf("zzqqxx")))
        assertFalse(JsonFilter.process(doc("cooking")).contains("ytfRemoved"))
    }
    @Test fun injectionJsReadsTheMarker() {
        val js = File("src/main/assets/injection.js").readText()
        assertTrue(js.contains("ytfRemoved"))
    }
}
