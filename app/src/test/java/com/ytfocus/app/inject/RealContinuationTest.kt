package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** Continuation responses built from REAL nodes (real5 channel-videos richGridRenderer cards + its continuationItemRenderer, real5/real6 search sections),
 *  trimmed verbatim into src/test/resources/real-continuation.json. The wrapper (appendContinuationItemsAction) is the one the other tests use:
 *  there is no captured continuation response in the repo yet, so wrapper key names are not from a capture.
 *  What must hold: removed cards leave every other item and the continuation token as they were, a fully filtered page keeps its token until the dead-search rule fires, non-card sections are never touched. */
class RealContinuationTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()   /* also puts the deadline; FilterConfig and the empty streak are process-wide */
    private val fx = JSONObject(javaClass.getResourceAsStream("/real-continuation.json")!!.readBytes().toString(Charsets.UTF_8))
    @Before fun up() { JsonFilter.resetEmptyStreak() }
    @After fun down() { JsonFilter.resetEmptyStreak() }

    private fun items(key: String): JSONArray = fx.getJSONArray(key)
    private fun cont(a: JSONArray): JSONObject = a.getJSONObject(a.length() - 1)
    private fun wrap(a: JSONArray, action: String = "onResponseReceivedCommands") =
        """{"$action":[{"appendContinuationItemsAction":{"continuationItems":$a}}]}"""
    private fun itemsOf(out: String, action: String = "onResponseReceivedCommands") =
        JSONObject(out).getJSONArray(action).getJSONObject(0).getJSONObject("appendContinuationItemsAction").getJSONArray("continuationItems")
    private fun run(c: Config, json: String): String { FilterConfig.update(c.copy(hideShorts = false, hideMixes = false, hidePlaylist = false)); return JsonFilter.process(json) }
    private fun hasCont(out: String) = out.contains("continuationItemRenderer")
    private val hideAll = Config(showKeywords = listOf("zzqqzz"))
    /* hideAll is a Show-only config: its dead-feed rule is SHOW_EMPTY_STREAK_MAX (20), not EMPTY_STREAK_MAX (5, hide-only; rig T23) */
    private val STREAK = JsonFilter.SHOW_EMPTY_STREAK_MAX

    @Test fun fixtureIsRealShaped() {
        val g = items("channelGrid")
        assertEquals(7, g.length())
        for (i in 0 until 6) assertTrue(g.getJSONObject(i).getJSONObject("richItemRenderer").getJSONObject("content").has("compactVideoRenderer"))
        val c = cont(g).getJSONObject("continuationItemRenderer")
        assertTrue(c.has("trigger")); assertTrue(c.getJSONObject("continuationEndpoint").has("continuationCommand"))
        assertTrue(c.getJSONObject("continuationEndpoint").getJSONObject("continuationCommand").getString("token").length > 20)
    }

    @Test fun removedCardsLeaveOtherItemsAndTheTokenIdentical() {
        val g = items("channelGrid")
        val before = (0 until g.length()).map { g.getJSONObject(it).toString() }
        val out = run(Config(keywords = listOf("overview", "open movies")), wrap(g))
        val after = itemsOf(out)
        assertEquals(5, after.length())
        assertEquals("order and content of survivors and of the token unchanged", before.drop(2), (0 until after.length()).map { after.getJSONObject(it).toString() })
        assertFalse(out.contains("What's New in Blender")); assertFalse(out.contains("Open Movies"))
    }

    @Test fun sameResultUnderEveryResponseWrapperName() {
        val g = items("channelGrid")
        for (w in listOf("onResponseReceivedCommands", "onResponseReceivedActions", "onResponseReceivedEndpoints")) {
            FilterConfig.update(Config(keywords = listOf("overview"), hideShorts = false, hideMixes = false, hidePlaylist = false))
            val out = JsonFilter.process(wrap(JSONArray(g.toString()), w))
            assertEquals(w, 6, itemsOf(out, w).length())
            assertTrue(w, hasCont(out))
        }
    }

    @Test fun aFullyFilteredPageKeepsItsTokenUntilTheDeadSearchRuleFires() {
        val g = items("channelGrid")
        val token = cont(g).toString()
        for (i in 1..STREAK) {
            val out = run(hideAll, wrap(JSONArray(g.toString())))
            val a = itemsOf(out)
            assertEquals("page $i: all 6 cards gone, only the token left", 1, a.length())
            assertEquals("page $i: token node identical", token, a.getJSONObject(0).toString())
        }
        val last = itemsOf(run(hideAll, wrap(JSONArray(g.toString()))))
        assertEquals("page ${STREAK + 1}: the page ends (no token), valid JSON, empty list", 0, last.length())
    }

    /* hide-only: the fixture's six card titles all hold "blender" or "bcon26" (checked against real-continuation.json), so these two words empty a page */
    private val hideOnlyAll = Config(keywords = listOf("blender", "bcon26"))

    @Test fun aHideOnlyFeedEndsAfterEmptyStreakMaxNotTheShowOnlyOne() {
        val g = items("channelGrid")
        val token = cont(g).toString()
        for (i in 1..JsonFilter.EMPTY_STREAK_MAX) {
            val a = itemsOf(run(hideOnlyAll, wrap(JSONArray(g.toString()))))
            assertEquals("page $i: all 6 cards gone, only the token left", 1, a.length())
            assertEquals("page $i: token node identical", token, a.getJSONObject(0).toString())
        }
        val last = itemsOf(run(hideOnlyAll, wrap(JSONArray(g.toString()))))
        assertEquals("page ${JsonFilter.EMPTY_STREAK_MAX + 1}: hide-only ends here (Show-only would go on to ${JsonFilter.SHOW_EMPTY_STREAK_MAX})", 0, last.length())
        assertTrue(JsonFilter.EMPTY_STREAK_MAX < JsonFilter.SHOW_EMPTY_STREAK_MAX)
    }

    @Test fun aHideOnlySurvivingCardResetsItsStreak() {
        val g = items("channelGrid")
        repeat(JsonFilter.EMPTY_STREAK_MAX) { run(hideOnlyAll, wrap(JSONArray(g.toString()))) }
        assertEquals(6, itemsOf(run(Config(keywords = listOf("overview")), wrap(JSONArray(g.toString())))).length())
        for (i in 1..JsonFilter.EMPTY_STREAK_MAX) assertTrue("page $i after reset keeps the token", hasCont(run(hideOnlyAll, wrap(JSONArray(g.toString())))))
        assertFalse("and the one after ends", hasCont(run(hideOnlyAll, wrap(JSONArray(g.toString())))))
    }

    @Test fun aSurvivingCardResetsTheStreak() {
        val g = items("channelGrid")
        repeat(STREAK) { run(hideAll, wrap(JSONArray(g.toString()))) }
        // one more empty page would cut the token; a page that keeps a card resets the count first
        val keep = itemsOf(run(Config(keywords = listOf("overview")), wrap(JSONArray(g.toString()))))
        assertEquals(6, keep.length())
        for (i in 1..STREAK) assertTrue("page $i after reset keeps the token", hasCont(run(hideAll, wrap(JSONArray(g.toString())))))
    }

    @Test fun theFirstPageInInitialDataNeverLosesItsToken() {
        val grid = items("channelGrid")
        val doc = """{"contents":{"richGridRenderer":{"contents":$grid}}}"""
        repeat(JsonFilter.EMPTY_STREAK_MAX * 2) { assertTrue("first page keeps the token", hasCont(run(hideAll, doc))) }
    }

    @Test fun realNonCardSectionsAreNeverTouched() {
        for (k in listOf("search", "searchPlaylist")) {
            val a = items(k)
            val txt = wrap(a)
            for (c in listOf(Config(keywords = listOf("a", "e", "lofi", "playlist")), hideAll, Config(hideChannels = listOf("lofi"), keywords = listOf("x")))) {
                assertSame("$k: nothing to remove, original text returned", txt, run(c, txt))
                repeat(JsonFilter.EMPTY_STREAK_MAX + 2) { assertSame(txt, run(c, txt)) }   // an unfiltered page never counts toward the streak
            }
            assertTrue(hasCont(txt))
        }
    }

    @Test fun pageOfNonCardsDoesNotAdvanceTheStreakOfRealCardPages() {
        val g = items("channelGrid"); val s = items("search")
        repeat(STREAK - 1) { run(hideAll, wrap(JSONArray(g.toString()))) }
        run(hideAll, wrap(s))
        assertTrue("STREAK-1 emptied pages + a no-op page: the next emptied page is the STREAK-th and still keeps its token", hasCont(run(hideAll, wrap(JSONArray(g.toString())))))
        assertFalse("the one after loses it", hasCont(run(hideAll, wrap(JSONArray(g.toString())))))
    }
}
