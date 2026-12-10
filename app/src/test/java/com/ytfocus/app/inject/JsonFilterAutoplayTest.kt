package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** ytInitialData of /watch carries contents.singleColumnWatchNextResults.autoplay (a bare watchEndpoint, no title).
 *  With disableAutoplay on it is removed; with it off the data is returned untouched (lane autoplay-strip). */
class JsonFilterAutoplayTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val data = """{"contents":{"singleColumnWatchNextResults":{"results":{"results":{"contents":[{"videoWithContextRenderer":{"headline":{"runs":[{"text":"Some video"}]}}}]}},"autoplay":{"autoplay":{"sets":[{"mode":"NORMAL","autoplayVideo":{"watchEndpoint":{"videoId":"1s0uNw72Z20"}}}],"countDownSecs":5}}}}}"""
    private fun has(j: String) = JSONObject(j).getJSONObject("contents").getJSONObject("singleColumnWatchNextResults").has("autoplay")

    @Test fun autoplayStrippedWhenDisabled() {
        FilterConfig.update(Config(disableAutoplay = true))
        val out = JsonFilter.processInitialData(data)
        assertFalse(has(out))
        assertTrue("other watch data stays", out.contains("Some video"))
    }
    @Test fun autoplayStrippedAlongsideKeywordFilter() {
        FilterConfig.update(Config(disableAutoplay = true, keywords = listOf("zzz")))
        assertFalse(has(JsonFilter.processInitialData(data)))
    }
    @Test fun twoColumnShapeAlsoStripped() {
        FilterConfig.update(Config(disableAutoplay = true))
        val out = JsonFilter.processInitialData(data.replace("singleColumn", "twoColumn"))
        assertFalse(JSONObject(out).getJSONObject("contents").getJSONObject("twoColumnWatchNextResults").has("autoplay"))
    }
    @Test fun unchangedWhenAutoplayAllowed() {
        FilterConfig.update(Config(disableAutoplay = false))
        assertEquals(data, JsonFilter.processInitialData(data))
    }
    @Test fun nonWatchDataUntouched() {
        FilterConfig.update(Config(disableAutoplay = true))
        val d = """{"contents":{"twoColumnBrowseResultsRenderer":{"x":1}}}"""
        assertEquals(d, JsonFilter.processInitialData(d))
    }
}
