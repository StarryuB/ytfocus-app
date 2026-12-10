package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * lane json-unkeyed-cards. NOT COMPILED, NOT RUN (gradle gate).
 * tests/fixtures/wire-watch-autoplay.json is cut from the real unauthenticated wire captures of /watch?v=aqz-KE-bpKQ (mob = m.youtube.com, desk = www.youtube.com):
 * only contents.*WatchNextResults.autoplay and playerOverlays.playerOverlayRenderer.autoplay (trackingParams replaced by X).
 * The old stripAutoplay removed only the first, so the up-next overlay card (title, channel, videoId) stayed in the data.
 * RED before the fix: overlayStrippedWhenDisabled*, blockedUpNext*. Guards: allowedUpNextKept, upNextLabelIsNotJudged, nonMatchingKept.
 */
class JsonOverlayAutoplayTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val fx = JSONObject(File("../tests/fixtures/wire-watch-autoplay.json").readText(Charsets.UTF_8))
    private val mob get() = fx.getJSONObject("mob").toString()
    private val desk get() = fx.getJSONObject("desk").toString()
    private fun overlay(j: String) = JSONObject(j).getJSONObject("playerOverlays").getJSONObject("playerOverlayRenderer").has("autoplay")
    private fun contents(j: String, col: String) = JSONObject(j).getJSONObject("contents").getJSONObject(col).has("autoplay")

    @Test fun fixtureHasBoth() {
        assertTrue(overlay(mob)); assertTrue(contents(mob, "singleColumnWatchNextResults"))
        assertTrue(overlay(desk)); assertTrue(contents(desk, "twoColumnWatchNextResults"))
    }
    @Test fun overlayStrippedWhenDisabledMobile() {
        FilterConfig.update(Config(disableAutoplay = true))
        val out = JsonFilter.processInitialData(mob)
        assertFalse(out, out.contains("playerOverlayAutoplayRenderer")); assertFalse(contents(out, "singleColumnWatchNextResults"))
        assertEquals(1, JSONObject(out).getJSONObject("playerOverlays").getJSONObject("playerOverlayRenderer").getInt("other"))
    }
    @Test fun overlayStrippedWhenDisabledDesktop() {
        FilterConfig.update(Config(disableAutoplay = true))
        val out = JsonFilter.processInitialData(desk)
        assertFalse(out, out.contains("playerOverlayAutoplayRenderer")); assertFalse(contents(out, "twoColumnWatchNextResults"))
    }
    @Test fun blockedUpNextKeywordMobile() {
        FilterConfig.update(Config(disableAutoplay = false, keywords = listOf("snow bear")))
        val out = JsonFilter.processInitialData(mob)
        assertFalse(overlay(out)); assertFalse(contents(out, "singleColumnWatchNextResults"))
    }
    @Test fun blockedUpNextKeywordDesktop() {
        FilterConfig.update(Config(disableAutoplay = false, keywords = listOf("ghibli")))
        val out = JsonFilter.processInitialData(desk)
        assertFalse(overlay(out)); assertFalse(contents(out, "twoColumnWatchNextResults"))
    }
    @Test fun blockedUpNextChannelDesktop() {
        FilterConfig.update(Config(disableAutoplay = false, hideChannels = listOf("HBO Max")))
        assertFalse(overlay(JsonFilter.processInitialData(desk)))
    }
    @Test fun allowedUpNextKept() {
        FilterConfig.update(Config(disableAutoplay = false))
        assertEquals(mob, JsonFilter.processInitialData(mob))
    }
    @Test fun nonMatchingKept() {
        FilterConfig.update(Config(disableAutoplay = false, keywords = listOf("zzzzqqq")))
        val out = JsonFilter.processInitialData(mob)
        assertTrue(overlay(out)); assertTrue(contents(out, "singleColumnWatchNextResults"))
    }
    /** the card's own title is the label "Up next": a keyword on it must not remove the card */
    @Test fun upNextLabelIsNotJudged() {
        FilterConfig.update(Config(disableAutoplay = false, keywords = listOf("up next")))
        assertTrue(overlay(JsonFilter.processInitialData(mob)))
    }

    /* real desk-watch: responseContext...webPrefetchData.navigationEndpoints = 3 watchEndpoints, all the up-next videoId (tests/dom-regression/prefetch-measure.mjs) */
    private fun prefetch(j: String) = JSONObject(j).getJSONObject("responseContext").getJSONObject("webResponseContextExtensionData").getJSONObject("webPrefetchData").getJSONArray("navigationEndpoints").length()
    @Test fun prefetchFixtureHasThree() { assertEquals(3, prefetch(desk)) }
    @Test fun prefetchDroppedWithBlockedUpNext() {
        FilterConfig.update(Config(disableAutoplay = false, keywords = listOf("ghibli")))
        assertEquals(0, prefetch(JsonFilter.processInitialData(desk)))
    }
    @Test fun prefetchDroppedWhenAutoplayDisabled() {
        FilterConfig.update(Config(disableAutoplay = true))
        assertEquals(0, prefetch(JsonFilter.processInitialData(desk)))
    }
    @Test fun prefetchKeptWhenUpNextAllowed() {
        FilterConfig.update(Config(disableAutoplay = false, keywords = listOf("zzzzqqq")))
        assertEquals(3, prefetch(JsonFilter.processInitialData(desk)))
    }
}
