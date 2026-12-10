package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/* Review of JsonFilter against the youtubei endpoints browse / reel / guide / search suggest (1.35).
   Tests named *Filtered pin what is filtered today; tests named *PassesToday pin KNOWN GAPS, so a future fix turns them red on purpose. */
class JsonFilterEndpointsTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun cfg(kw: List<String> = emptyList(), shorts: Boolean = false, ch: List<String> = emptyList()) =
        Config(hideShorts = shorts, hideMixes = false, hidePlaylist = false, keywords = kw, hideChannels = ch)
    private fun run(c: Config, json: String): String { FilterConfig.update(c); return JsonFilter.process(json) }
    private fun vid(id: String, title: String, ch: String = "Chan") =
        """{"videoRenderer":{"videoId":"$id","title":{"runs":[{"text":"$title"}]},"ownerText":{"runs":[{"text":"$ch"}]}}}"""

    @Test fun browseContinuationAppendActionIsFiltered() {
        val j = """{"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[${vid("a", "skibidi toilet")},${vid("b", "calm piano")}]}}]}"""
        val o = run(cfg(listOf("skibidi")), j)
        assertFalse(o.contains("skibidi")); assertTrue(o.contains("calm piano"))
    }
    @Test fun reloadContinuationItemsCommandIsFiltered() {
        val j = """{"onResponseReceivedEndpoints":[{"reloadContinuationItemsCommand":{"slot":"X","continuationItems":[${vid("a", "skibidi")},${vid("b", "ok")}]}}]}"""
        val o = run(cfg(listOf("skibidi")), j)
        assertFalse(o.contains("skibidi")); assertTrue(o.contains("\"ok\""))
    }
    @Test fun channelHideAppliesToBrowseItems() {
        val o = run(cfg(ch = listOf("Noisy")), """{"contents":[${vid("a", "t1", "Noisy")},${vid("b", "t2", "Fine")}]}""")
        assertFalse(o.contains("Noisy")); assertTrue(o.contains("Fine"))
    }
    /* BY DESIGN: a reelWatchSequence entry is a bare reelWatchEndpoint (videoId only), it carries no title, so keyword filtering structurally cannot apply to it. */
    @Test fun reelWatchSequenceCarriesNoTitleSoKeywordsCannotApplyPassesToday() {
        val j = """{"entries":[{"command":{"reelWatchEndpoint":{"videoId":"S1"}}},{"command":{"reelWatchEndpoint":{"videoId":"S2"}}}]}"""
        val o = run(cfg(listOf("skibidi"), shorts = true), j)
        assertTrue("gap: entries are bare endpoints, nothing to match or remove", o.contains("S1") && o.contains("S2"))
    }
    @Test fun reelItemRendererWithHeadlineIsRemovedByHideShortsAndByKeyword() {
        val r = """{"reelItemRenderer":{"videoId":"S1","headline":{"simpleText":"skibidi short"}}}"""
        assertFalse(run(cfg(shorts = true), """{"contents":[$r]}""").contains("S1"))
        assertFalse(run(cfg(listOf("skibidi")), """{"contents":[$r]}""").contains("S1"))
    }
    /* BY DESIGN: guide subscription entries are the user's own subscribed-channel navigation. They must never be keyword- or channel-filtered. */
    @Test fun guideSubscriptionEntriesAreNotFilteredPassesToday() {
        val j = """{"items":[{"guideSectionRenderer":{"items":[{"guideEntryRenderer":{"formattedTitle":{"simpleText":"Noisy"},"entryData":{"guideEntryData":{"guideEntryId":"UC1"}}}}]}}]}"""
        assertTrue("gap (by design?): the sidebar guide lists channels unfiltered", run(cfg(ch = listOf("Noisy"), kw = listOf("noisy")), j).contains("Noisy"))
    }
    @Test fun searchSuggestionsWithAHideKeywordAreDroppedAndOthersKept() {
        val j = """{"responseContext":{},"searchSuggestions":[{"searchSuggestionRenderer":{"suggestion":{"runs":[{"text":"skibidi toilet"}]}}},{"searchSuggestionRenderer":{"suggestion":{"runs":[{"text":"piano"}]}}}]}"""
        val o = run(cfg(listOf("skibidi")), j)
        assertFalse(o.contains("skibidi")); assertTrue(o.contains("piano"))
    }
    @Test fun searchSuggestionsAreUntouchedWithNoHideKeywordOrWithShowOnly() {
        val j = """{"searchSuggestions":[{"searchSuggestionRenderer":{"suggestion":{"runs":[{"text":"anything"}]}}}]}"""
        assertTrue(run(cfg(shorts = true), j).contains("anything"))
        FilterConfig.update(Topics.compile(cfg(), listOf(Topic("s", true, true, listOf("music")))))
        assertTrue("show-only does not apply to a query", JsonFilter.process(j).contains("anything"))
    }
    @Test fun searchSuggestionExactAndStartsWithModesApply() {
        val j = """{"searchSuggestions":[{"searchSuggestionRenderer":{"suggestion":{"simpleText":"game night"}}},{"searchSuggestionRenderer":{"suggestion":{"simpleText":"gamer"}}},{"searchSuggestionRenderer":{"suggestion":{"simpleText":"review x"}}},{"searchSuggestionRenderer":{"suggestion":{"simpleText":"a review"}}}]}"""
        val o = run(cfg(listOf("=game", "^review")), j)
        assertFalse(o.contains("game night")); assertFalse(o.contains("review x"))
        assertTrue(o.contains("gamer")); assertTrue(o.contains("a review"))
    }
    @Test fun moreRendererTypesAreFilteredByKeyword() {
        for (k in listOf("videoCardRenderer", "movieRenderer", "compactRadioRenderer", "gridPlaylistRenderer")) {
            val j = """{"contents":[{"$k":{"title":{"simpleText":"skibidi $k"}}},{"$k":{"title":{"simpleText":"calm $k"}}}]}"""
            val o = run(cfg(listOf("skibidi")), j)
            assertFalse("$k", o.contains("skibidi")); assertTrue("$k keeps others", o.contains("calm $k"))
        }
    }
    @Test fun deepNestingBeyondTheShelfCapStillFiltersTheLeafItself() {
        var s = "[" + vid("a", "skibidi") + "]"
        repeat(30) { s = """{"x":$s}""" }
        assertFalse(run(cfg(listOf("skibidi")), s).contains("skibidi"))
    }
    @Test fun nonJsonAndEmptyBodiesComeBackUnchanged() {
        FilterConfig.update(cfg(listOf("skibidi")))
        for (b in listOf("", "<html>skibidi</html>", ")]}'\n{\"a\":1}", "[]")) assertEquals(b, JsonFilter.process(b))
    }
}
