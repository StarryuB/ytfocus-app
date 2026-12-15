package com.ytfocus.app.inject

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The two additions of the scale round: a "ch:" line blocks a whole channel, and a pattern that runs past the time budget
 * switches itself off instead of stalling every card. The shared vectors (tests/fixtures/kw-rules-vectors.json) cover the
 * channel rule through JsonFilter.Blocker; this class covers the budget, which no fixed table can express.
 */
class KeywordRuleRegexBudgetTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @After fun restoreBudget() {
        KeywordRule.regexSingleBudgetMs = 8.0
        KeywordRule.clearSlowPatterns()
    }

    @Test fun aPatternOverTheBudgetIsSwitchedOffAndReported() {
        KeywordRule.regexSingleBudgetMs = 0.0000001   /* any evaluation trips it */
        val k = JsonFilter.Kw("re:^a")
        assertTrue("the first call still answers with its own result", k.matches(JsonFilter.norm("abc")))
        assertTrue("it is off from then on", k.isOff())
        assertFalse("a later card is judged as if the line were not there", k.matches(JsonFilter.norm("abc")))
        assertEquals(listOf("^a"), KeywordRule.disabledPatterns.toList())
    }

    @Test fun aFastPatternStaysOn() {
        val k = JsonFilter.Kw("re:^a")
        repeat(200) { assertTrue(k.matches(JsonFilter.norm("abc"))) }
        assertFalse(k.isOff())
        assertTrue(KeywordRule.disabledPatterns.isEmpty())
    }

    /** The blocker judges card by card: the card that tripped the budget is still judged by that answer, the next one is not. */
    @Test fun theBlockerKeepsJudgingAfterAPatternIsSwitchedOff() {
        KeywordRule.regexSingleBudgetMs = 0.0000001
        val bl = JsonFilter.Blocker(Config(keywords = listOf("re:^a")))
        assertEquals(true, bl.blocks(bl.norm("abc"), ""))
        assertEquals(false, bl.blocks(bl.norm("abc"), ""))
        assertEquals(1, KeywordRule.disabledPatterns.size)
    }

    @Test fun channelLinesAreReadAndAreNotKeywords() {
        val lines = listOf("ch:Kênh A", "prank", "ch:=Kênh B", "ch:", "  ch: Kênh A  ")
        assertEquals(listOf("kenh a", "kenh b"), KeywordRule.channelLines(lines))
        val rules = KeywordRule.parseLines(lines)
        assertEquals("only prank is a keyword", listOf("prank"), rules.map { it.phrase })
        assertNull("an empty ch: is not a channel rule", KeywordRule.channelOf("ch:"))
        assertEquals("kenh a", KeywordRule.channelOf("ch: Kênh A"))
    }

    @Test fun aChannelRuleBlocksWhateverTheTitleSays() {
        val bl = JsonFilter.Blocker(Config(keywords = listOf("ch:ForrestKnight")))
        assertTrue(bl.blocks(bl.norm("calm piano lofi"), bl.norm("ForrestKnight")))
        assertFalse("a longer channel name is not the same channel", bl.blocks(bl.norm("calm piano lofi"), bl.norm("ForrestKnightX")))
        assertFalse("a card without a channel is not blocked by a channel rule", bl.blocks(bl.norm("calm piano lofi"), ""))
    }
}
