package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** REAL path from the m.youtube watch fixture (tests/dom-regression/fixtures/watch.html.gz, ytInitialData):
 *  playerOverlays.playerOverlayRenderer.endScreen.watchNextEndScreenRenderer.results[].endScreenVideoRenderer (12 cards).
 *  processPlayer only handles the player response; this payload sits in ytInitialData. */
class EndScreenInitialDataTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val data = "{\"contents\":{\"twoColumnWatchNextResults\":{}},\"playerOverlays\":{\"playerOverlayRenderer\":{\"endScreen\":{\"watchNextEndScreenRenderer\":{\"results\":[{\"endScreenVideoRenderer\":{\"videoId\":\"PZHR29X75Hk\"}}]}},\"other\":{\"x\":1}}}}"

    @Test fun hideEndscreenDropsTheInitialDataEndScreen() {
        FilterConfig.update(Config(hideEndscreen = true))
        val out = JsonFilter.processInitialData(data)
        assertFalse(out, out.contains("watchNextEndScreenRenderer"))
        assertTrue("the rest of playerOverlayRenderer is kept", JSONObject(out).getJSONObject("playerOverlays").getJSONObject("playerOverlayRenderer").has("other"))
    }

    @Test fun endscreenOffKeepsIt() {
        FilterConfig.update(Config(hideEndscreen = false))
        assertTrue(JsonFilter.processInitialData(data).contains("watchNextEndScreenRenderer"))
    }
}
