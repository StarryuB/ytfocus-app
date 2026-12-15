package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * Lane empty-fast. Rig measurement (chromelane41/42, Cromite 153, build 1.35): a search that matches no Show-only topic
 * shows an empty page for 20-30 s. Every /youtubei/v1/search continuation response comes back filtered to nothing but
 * its continuationItemRenderer, so YouTube pages on (13 requests in 10 s, 18 in 30 s, ~0.6 s each) until its results
 * run out and only then draws "No more results".
 * Wanted: after EMPTY_STREAK_MAX consecutive continuation responses that the filter emptied completely, the next one
 * loses its continuationItemRenderer, so the page ends at once. Any response that keeps a card resets the streak.
 * RED: JsonFilter.resetEmptyStreak() and JsonFilter.EMPTY_STREAK_MAX do not exist yet. NOT RUN (no gradle on Y).
 */
class EmptyFastTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun video(t: String) = """{"videoRenderer":{"title":{"runs":[{"text":"$t"}]}}}"""
    private val cont = """{"continuationItemRenderer":{"trigger":"CONTINUATION_TRIGGER_ON_ITEM_SHOWN","continuationEndpoint":{"continuationCommand":{"token":"T"}}}}"""
    private fun page(vararg titles: String): String {
        val items = titles.joinToString(",") { """{"itemSectionRenderer":{"contents":[${video(it)}]}}""" }
        val sep = if (titles.isEmpty()) "" else ","
        return """{"onResponseReceivedCommands":[{"appendContinuationItemsAction":{"continuationItems":[$items$sep$cont]}}]}"""
    }
    private fun run(json: String): String = JsonFilter.process(json)
    private fun hasCont(out: String) = out.contains("continuationItemRenderer")

    @Before fun setUp() {
        FilterConfig.update(Config(keywords = listOf("game")))
        JsonFilter.resetEmptyStreak()
    }

    @Test fun continuationKeptWhileStreakBelowMax() {
        repeat(JsonFilter.EMPTY_STREAK_MAX) { i ->
            assertTrue("page ${i + 1} keeps its continuation", hasCont(run(page("Game night"))))
        }
    }

        @Test fun continuationKeptAfterMaxEmptyPages() {
        repeat(JsonFilter.EMPTY_STREAK_MAX + 30) { run(page("Game night")) }
        val out = run(page("Game night two"))
        assertTrue("the owner 2026-12-12: a filtered search keeps paging, the continuation is never removed", hasCont(out))
        JSONObject(out) // still valid JSON
    }

    @Test fun keptCardResetsStreak() {
        repeat(JsonFilter.EMPTY_STREAK_MAX) { run(page("Game night")) }
        assertTrue(hasCont(run(page("Kotlin tutorial"))))
        repeat(JsonFilter.EMPTY_STREAK_MAX) { assertTrue(hasCont(run(page("Game night")))) }
    }

    @Test fun pageWithoutAnyRemovalNeverCounts() {
        repeat(JsonFilter.EMPTY_STREAK_MAX + 3) { assertTrue(hasCont(run(page("Kotlin tutorial")))) }
    }

    @Test fun emptyPageWithNothingToFilterIsNotCounted() {
        repeat(JsonFilter.EMPTY_STREAK_MAX + 3) { assertTrue(hasCont(run(page()))) }
    }
}
