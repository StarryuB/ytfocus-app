package com.ytfocus.app.inject

import org.junit.Before
import org.junit.Test
import org.junit.Assert.*

/** the owner 2026-12-12: nothing may end a page the filter emptied, because the card that survives can sit several
 *  batches deep. Six emptied batches, then a page with a surviving card: it must come through with its token. */
class LateSurvivorTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val cont = """{"continuationItemRenderer":{"token":"T"}}"""
    private fun page(vararg items: String) = """{"onResponseReceivedCommands":[{"appendContinuationItemsAction":{"continuationItems":[${items.joinToString(",")}]}}]}"""
    private fun video(title: String) = """{"videoRenderer":{"title":{"runs":[{"text":"$title"}]}}}"""

    @Before fun up() { FilterConfig.update(Config(keywords = listOf("badword"))); JsonFilter.resetEmptyStreak() }

    @Test fun aSurvivorSixEmptiedBatchesDeepIsReachedWithItsToken() {
        for (i in 1..6) {
            val out = JsonFilter.process(page(video("badword $i"), cont))
            assertTrue("batch $i keeps its continuation token", out.contains("continuationItemRenderer"))
            assertFalse("batch $i drops its blocked card", out.contains("badword $i"))
        }
        val out = JsonFilter.process(page(video("good video"), cont))
        assertTrue("the surviving card comes through", out.contains("good video"))
        assertTrue("and its token comes with it", out.contains("continuationItemRenderer"))
    }

    @Test fun twentyEmptiedBatchesStillKeepTheTokenForAShowOnlyFeed() {
        FilterConfig.update(Config(showKeywords = listOf("zzz"), hideShorts = false, hideMixes = false, hidePlaylist = false))
        JsonFilter.resetEmptyStreak()
        for (i in 1..20) assertTrue("page $i keeps its token", JsonFilter.process(page(video("other $i"), cont)).contains("continuationItemRenderer"))
        val out = JsonFilter.process(page(video("zzz match"), cont))
        assertTrue("the matching card comes through at page 21", out.contains("zzz match"))
    }
}

