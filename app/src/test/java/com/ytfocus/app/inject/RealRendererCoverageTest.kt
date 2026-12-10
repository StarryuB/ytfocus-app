package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/** Renderer names with a real videoId + title in the captured ytInitialData (watch.html.gz endScreen, channel.html.gz featured video)
 *  that VIDEO_KEYS did not list, so a keyword never hid them. Shapes trimmed from the captures. */
class RealRendererCoverageTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun t(s: String) = "{\"runs\":[{\"text\":\"$s\"}]}"
    private fun run(data: String): String { FilterConfig.update(Config(keywords = listOf("zzbad"), hideEndscreen = false)); /* hideEndscreen (default on) drops the whole endScreen, see stripEndScreen */ return JsonFilter.processInitialData(data) }

    @Test fun endScreenVideoWithKeywordIsRemoved() {
        val bad = "{\"endScreenVideoRenderer\":{\"videoId\":\"BADID\",\"title\":${t("zzbad clip")},\"navigationEndpoint\":{\"watchEndpoint\":{\"videoId\":\"BADID\"}}}}"
        val good = "{\"endScreenVideoRenderer\":{\"videoId\":\"GOODID\",\"title\":${t("cat")},\"navigationEndpoint\":{\"watchEndpoint\":{\"videoId\":\"GOODID\"}}}}"
        val out = run("{\"playerOverlays\":{\"playerOverlayRenderer\":{\"endScreen\":{\"watchNextEndScreenRenderer\":{\"results\":[$bad,$good]}}}}}")
        assertFalse(out, out.contains("BADID")); assertTrue(out.contains("GOODID"))
    }
    @Test fun channelFeaturedVideoWithKeywordIsRemoved() {
        val bad = "{\"channelFeaturedVideoRenderer\":{\"videoId\":\"BADID\",\"title\":${t("zzbad trailer")},\"navigationEndpoint\":{\"watchEndpoint\":{\"videoId\":\"BADID\"}}}}"
        val good = "{\"videoRenderer\":{\"videoId\":\"GOODID\",\"title\":${t("cat")}}}"
        val out = run("{\"contents\":{\"items\":[$bad,$good]}}")
        assertFalse(out, out.contains("BADID")); assertTrue(out.contains("GOODID"))
    }
}
