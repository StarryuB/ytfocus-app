package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * lane api-responses-oracle. NOT COMPILED, NOT RUN (gradle gate).
 * The proxy path (Http1 -> JsonFilter.processCounted) filtered /youtubei/v1/next with the tree walk only; the up-next overlay, contents.*.autoplay,
 * endScreen and webPrefetchData of a real /next answer (tests/dom-regression/api-oracle.mjs on api-desk-next: overlay 1, endScreen 1, autoplay 1, prefetch 1)
 * were never touched. The fixture tests/fixtures/wire-watch-autoplay.json (desk) has the same paths.
 * RED before the fix: blockedUpNextRemovedOnNextAnswer, endScreenDroppedOnNextAnswer. Guards: counters, cleanAnswerIdentical, filterOffUntouched.
 */
class NextApiOverlayTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val desk get() = JSONObject(File("../tests/fixtures/wire-watch-autoplay.json").readText(Charsets.UTF_8)).getJSONObject("desk").toString()
    private fun overlay(j: String) = JSONObject(j).getJSONObject("playerOverlays").getJSONObject("playerOverlayRenderer").has("autoplay")
    private fun prefetch(j: String) = JSONObject(j).getJSONObject("responseContext").getJSONObject("webResponseContextExtensionData").getJSONObject("webPrefetchData").getJSONArray("navigationEndpoints").length()

    @Test fun blockedUpNextRemovedOnNextAnswer() {
        FilterConfig.update(Config(disableAutoplay = false, keywords = listOf("ghibli")))
        var filtered = 0
        val out = JsonFilter.processCounted(desk, false, {}) { filtered++ }
        assertEquals(1, filtered)
        assertFalse(overlay(out)); assertEquals(0, prefetch(out))
        assertFalse(JSONObject(out).getJSONObject("contents").getJSONObject("twoColumnWatchNextResults").has("autoplay"))
    }
    @Test fun endScreenDroppedOnNextAnswer() {
        FilterConfig.update(Config(hideEndscreen = true, keywords = listOf("zzzzqqq")))
        val d = """{"playerOverlays":{"playerOverlayRenderer":{"endScreen":{"watchNextEndScreenRenderer":{"results":[]}},"other":1}}}"""
        val out = JsonFilter.processCounted(d, false, {}) {}
        assertFalse(out, out.contains("watchNextEndScreenRenderer")); assertTrue(out.contains("other"))
    }
    @Test fun cleanAnswerIdentical() {
        FilterConfig.update(Config(disableAutoplay = false, hideEndscreen = false, keywords = listOf("zzzzqqq")))
        val d = desk
        assertEquals(d, JsonFilter.processCounted(d, false, {}) {})
    }
    @Test fun skippedWhenTreeNotFiltered() {
        FilterConfig.update(Config(keywords = listOf("ghibli")))
        var skipped = 0
        val bad = "{not json"
        assertEquals(bad, JsonFilter.processCounted(bad, false, { skipped++ }) {})
        assertEquals(1, skipped)
    }
    @Test fun filterOffUntouched() {
        /* "filter off" means the autoplay and end-screen strips off too: disableAutoplay and disableAnnotations are on by default */
        FilterConfig.update(Config(disableAutoplay = false, disableAnnotations = false, hideEndscreen = false, hideEndcards = false))
        val d = desk
        assertEquals(d, JsonFilter.processCounted(d, false, {}) {})
    }
}
