package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/** hideEndcards was the one JsonFilter-backed toggle with no JVM test: processPlayer drops "cards" only when it is on. */
class HideEndcardsPlayerTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val p = "{\"cards\":{\"cardCollectionRenderer\":{}},\"endscreen\":{\"a\":1},\"videoDetails\":{\"videoId\":\"x\"}}"
    @Test fun onDropsCardsOnly() {
        FilterConfig.update(Config(hideEndcards = true, hideEndscreen = false))
        val out = JsonFilter.processPlayer(p)
        assertFalse(out, out.contains("cardCollectionRenderer")); assertTrue(out.contains("endscreen")); assertTrue(out.contains("videoDetails"))
    }
    @Test fun offKeepsCards() {
        FilterConfig.update(Config(hideEndcards = false, hideEndscreen = false, disableAutoplay = false))
        assertEquals(p, JsonFilter.processPlayer(p))
    }
}
