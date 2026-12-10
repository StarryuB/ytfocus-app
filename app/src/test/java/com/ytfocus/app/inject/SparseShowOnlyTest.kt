package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * lane/outcome-filtered-r7, T23. With a Show-only topic almost every page is fully filtered (that is the point of the mode), so the
 * dead-search cut-off of 5 emptied pages ended the list at continuation #6 while the matching card sat at #9.
 * Wanted: Show-only uses SHOW_EMPTY_STREAK_MAX (20); Hide keeps EMPTY_STREAK_MAX (5). Both are still a ceiling: a feed with no match ends.
 * RED: JsonFilter.SHOW_EMPTY_STREAK_MAX does not exist yet. SYNTHETIC pages. NOT COMPILED, NOT RUN (gradle paused).
 */
class SparseShowOnlyTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun video(t: String) = """{"videoRenderer":{"title":{"runs":[{"text":"$t"}]}}}"""
    private val cont = """{"continuationItemRenderer":{"token":"T"}}"""
    private fun page(t: String) = """{"onResponseReceivedCommands":[{"appendContinuationItemsAction":{"continuationItems":[${video(t)},$cont]}}]}"""
    private fun hasCont(s: String) = s.contains("continuationItemRenderer")
    @Before fun setUp() { FilterConfig.update(Config(showKeywords = listOf("kotlin"))); JsonFilter.resetEmptyStreak() }

    @Test fun showOnlyThresholdIsLargerThanHideAndPastTheObservedMatch() {
        assertEquals(20, JsonFilter.SHOW_EMPTY_STREAK_MAX); assertTrue(JsonFilter.SHOW_EMPTY_STREAK_MAX > JsonFilter.EMPTY_STREAK_MAX)
        assertTrue("the rig match sat at continuation #9", JsonFilter.SHOW_EMPTY_STREAK_MAX >= 2 * 9 - 1)
    }
    @Test fun eightEmptyPagesThenAMatchStillWorksInShowOnly() {
        repeat(8) { assertTrue("page ${it + 1} keeps its continuation", hasCont(JsonFilter.process(page("cooking $it")))) }
        val m = JsonFilter.process(page("kotlin tips"))
        assertTrue(m.contains("kotlin tips")); assertTrue(hasCont(m))
    }
    @Test fun showOnlyListStillEndsAfterTheCeiling() {
        repeat(JsonFilter.SHOW_EMPTY_STREAK_MAX) { assertTrue(hasCont(JsonFilter.process(page("cooking $it")))) }
        assertFalse("no match in 20 pages: the list ends (bounded, not an endless scroll)", hasCont(JsonFilter.process(page("cooking last"))))
    }
    @Test fun aMatchingCardInTheStreakRestartsTheCount() {
        repeat(15) { JsonFilter.process(page("cooking $it")) }
        assertTrue(hasCont(JsonFilter.process(page("kotlin tips"))))
        repeat(JsonFilter.SHOW_EMPTY_STREAK_MAX) { assertTrue(hasCont(JsonFilter.process(page("cooking again $it")))) }
    }
    @Test fun hideOnlyKeepsTheShortThreshold() {
        FilterConfig.update(Config(keywords = listOf("cooking"))); JsonFilter.resetEmptyStreak()
        repeat(JsonFilter.EMPTY_STREAK_MAX) { assertTrue(hasCont(JsonFilter.process(page("cooking $it")))) }
        assertFalse(hasCont(JsonFilter.process(page("cooking last"))))
    }
    @Test fun showAndHideTogetherUseTheShowThreshold() {
        FilterConfig.update(Config(keywords = listOf("cooking"), showKeywords = listOf("kotlin"))); JsonFilter.resetEmptyStreak()
        repeat(8) { assertTrue(hasCont(JsonFilter.process(page("cooking $it")))) }
    }
}
