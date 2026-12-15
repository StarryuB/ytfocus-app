package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** The mobile playlist continuation token is continuationItemViewModel, not continuationItemRenderer (rig capture
 *  continuation-capture/playlist-mobile, queue v49: every batch's appendContinuationItemsAction ends in one
 *  continuationItemViewModel). the owner 2026-12-12: nothing cuts a continuation any more, in either token form, so a fully
 *  filtered mobile playlist keeps paging until a card survives. Fixture: REAL nodes (batch-001's first
 *  lockupViewModel and its continuationItemViewModel token under the captured onResponseReceivedActions wrapper), trimmed
 *  verbatim into src/test/resources/playlist-mobile-continuation.json. */
class EmptyStreakViewModelTokenTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()   /* also puts the deadline; FilterConfig and the empty streak are process-wide */
    private val fx = JSONObject(javaClass.getResourceAsStream("/playlist-mobile-continuation.json")!!.readBytes().toString(Charsets.UTF_8))
    @Before fun up() { JsonFilter.resetEmptyStreak() }
    @After fun down() { JsonFilter.resetEmptyStreak() }

    private fun hasToken(out: String) = out.contains("continuationItemViewModel")

    @Test fun deadFeedKeepsViewModelToken() {
        /* a hide keyword on the real title empties every batch; the token must survive all of them (the owner 2026-12-12) */
        FilterConfig.update(Config(keywords = listOf("Specificity")))
        var out = JsonFilter.process(fx.toString())
        assertFalse("the hide keyword must remove the real lockupViewModel (otherwise this test measures nothing)", out.contains("Specificity"))
        repeat(60) { out = JsonFilter.process(fx.toString()) }
        assertTrue("a fully filtered mobile playlist keeps its continuation token so the next batch is pulled", hasToken(out))
    }

    @Test fun tokenSurvivesWhileItemSurvives() {
        FilterConfig.update(Config())
        var out = ""
        repeat(JsonFilter.EMPTY_STREAK_MAX + 1) { out = JsonFilter.process(fx.toString()) }
        assertTrue("defaults remove nothing on this playlist batch, so the token must survive any number of batches", hasToken(out))
    }
}
