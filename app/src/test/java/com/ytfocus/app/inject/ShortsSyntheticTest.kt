package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * SYNTHETIC characterization (lane json-shorts). The shapes below are written by hand from the known Shorts renderer layout,
 * NOT taken from a capture: real5/6/7 hold no Shorts data node (checked 2026-12-07). They pin what JsonFilter does today.
 * Replace with a real fixture when the real8 Shorts capture exists. NOT RUN (no gradle on Y).
 */
class ShortsSyntheticTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun lockup(title: String, views: String = "1.2M views") =
        """{"shortsLockupViewModel":{"entityId":"shorts-shelf-item-abcdefghijk","accessibilityText":"$title, $views - play Short","overlayMetadata":{"primaryText":{"content":"$title"},"secondaryText":{"content":"$views"}}}}"""
    private fun reel(title: String) = """{"reelItemRenderer":{"videoId":"abcdefghijk","headline":{"simpleText":"$title"}}}"""
    private fun rich(inner: String) = """{"richItemRenderer":{"content":$inner}}"""
    private val cont = """{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"TOK"}}}}"""
    private fun feed(vararg items: String) = """{"contents":[${items.joinToString(",")}]}"""
    private fun contResp(vararg items: String) =
        """{"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[${items.joinToString(",")},$cont]}}]}"""
    private fun run(cfg: Config, json: String): String { FilterConfig.update(cfg); JsonFilter.resetEmptyStreak(); return JsonFilter.process(json) }
    private fun count(out: String, s: String) = out.split(s).size - 1

    @Before fun setUp() { JsonFilter.resetEmptyStreak() }

    @Test fun hideShortsRemovesBothShapesInFeedAndRichItem() {
        val out = run(Config(hideShorts = true), feed(lockup("a"), reel("b"), rich(lockup("c")), rich(reel("d")), """{"videoRenderer":{"title":{"runs":[{"text":"ok"}]}}}"""))
        assertEquals(1, JSONObject(out).getJSONArray("contents").length())
    }

    @Test fun keywordMatchesShortTitleWhenShortsShown() {
        val cfg = Config(hideShorts = false, keywords = listOf("game"))
        val out = run(cfg, feed(lockup("Game night"), reel("Big game"), rich(lockup("Game clip")), lockup("Kotlin tips")))
        assertEquals(1, count(out, "shortsLockupViewModel"))
        assertTrue(out.contains("Kotlin tips"))
        assertFalse(out.contains("reelItemRenderer"))
    }

    @Test fun secondaryTextOfShortDoesNotFeedKeywordMatch() {
        val out = run(Config(hideShorts = false, keywords = listOf("game")), feed(lockup("Kotlin tips", "Game Channel - 1M views")))
        assertTrue("views/channel line is not the title", out.contains("shortsLockupViewModel"))
    }

    @Test fun showOnlyJudgesShortByTitleAlone() {
        val cfg = Config(hideShorts = false, showKeywords = listOf("kotlin"))
        val out = run(cfg, feed(lockup("Kotlin tips"), lockup("Cooking pasta"), reel("Cooking eggs"), reel("Kotlin flows")))
        assertTrue(out.contains("Kotlin tips")); assertTrue(out.contains("Kotlin flows"))
        assertFalse(out.contains("Cooking"))
    }

    @Test fun hideChannelsCannotMatchAShort() {
        val out = run(Config(hideShorts = false, hideChannels = listOf("Some Channel")), feed(lockup("Some Channel clip")))
        assertTrue("no channel text in the lockup: hide-channel rules do not apply", out.contains("shortsLockupViewModel"))
    }

    @Test fun continuationFiltersShortsAndKeepsToken() {
        val out = run(Config(hideShorts = false, keywords = listOf("game")), contResp(rich(lockup("Game night")), rich(lockup("Kotlin tips")), rich(reel("Game two"))))
        assertEquals(1, count(out, "shortsLockupViewModel"))
        assertFalse(out.contains("reelItemRenderer"))
        assertTrue(out.contains("TOK"))
    }

        @Test fun continuationHideShortsKeepsTheToken() {
        val cfg = Config(hideShorts = true)
        FilterConfig.update(cfg)
        repeat(JsonFilter.EMPTY_STREAK_MAX + 20) { assertTrue(JsonFilter.process(contResp(rich(lockup("a")), rich(reel("b")))).contains("TOK")) }
        assertTrue("a fully emptied page keeps its token (the owner 2026-12-12)", JsonFilter.process(contResp(rich(lockup("a")))).contains("TOK"))
    }
}
