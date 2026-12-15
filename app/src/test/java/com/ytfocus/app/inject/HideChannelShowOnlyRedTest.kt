package com.ytfocus.app.inject

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import com.ytfocus.app.proxy.IsolatedFilterState

/**
 * (4) lane/red-5, base a042f15. Property: hideChannels and Show-only (showKeywords / showChannels) together. Rule read in Blocker.blocks: a hide
 * keyword or hide channel blocks first, and Show-only then keeps only matches. So "hide wins" when a card matches both. Prediction: PASS on all
 * (guards for a rule the code has but no test pins). The two tests marked [DECISION] pin MY reading of the rule; if the owner wants "show wins", they are the ones to flip.
 * SYNTHETIC cards. Not compiled or run by the author.
 */
class HideChannelShowOnlyRedTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()   /* test-reliability4: ProcessStateRulePinTest */
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val isolated = IsolatedFilterState()
    @Before fun reset() { JsonFilter.resetEmptyStreak() }

    private fun card(title: String, channel: String) =
        """{"videoRenderer":{"videoId":"v${title.hashCode()}","title":{"runs":[{"text":"$title"}]},"ownerText":{"runs":[{"text":"$channel"}]}}}"""
    private fun run(cfg: Config, vararg cards: String): String {
        FilterConfig.update(cfg)
        return JsonFilter.process("""{"contents":[${cards.joinToString(",")}]}""")
    }
    private val kotlinOnA = card("Kotlin tips", "ChanA")
    private val kotlinOnB = card("Kotlin deep dive", "ChanB")
    private val cookOnA = card("Cooking pho", "ChanA")
    private val cookOnC = card("Cooking soup", "ChanC")

    @Test fun hiddenChannelRemovesItsMatchingTopicCard() { // [DECISION] hide wins over show
        val o = run(Config(hideChannels = listOf("ChanA"), showKeywords = listOf("kotlin")), kotlinOnA, kotlinOnB)
        assertFalse(o.contains("Kotlin tips")); assertTrue(o.contains("Kotlin deep dive"))
    }
    @Test fun hiddenChannelAlsoWinsOverShowChannels() { // [DECISION]
        val o = run(Config(hideChannels = listOf("ChanA"), showChannels = listOf("ChanA", "ChanB")), kotlinOnA, kotlinOnB)
        assertFalse(o.contains("Kotlin tips")); assertTrue(o.contains("Kotlin deep dive"))
    }
    @Test fun showOnlyStillDropsNonMatchingCardsFromOtherChannels() {
        val o = run(Config(hideChannels = listOf("ChanA"), showKeywords = listOf("kotlin")), kotlinOnB, cookOnC)
        assertTrue(o.contains("Kotlin deep dive")); assertFalse(o.contains("Cooking soup"))
    }
    @Test fun hideChannelDoesNotHideOthersWithoutShowOnly() {
        val o = run(Config(hideChannels = listOf("ChanA")), cookOnA, cookOnC)
        assertFalse(o.contains("Cooking pho")); assertTrue(o.contains("Cooking soup"))
    }
    @Test fun hideChannelIsExactNotSubstring() {
        val o = run(Config(hideChannels = listOf("ChanA"), showKeywords = listOf("kotlin")), card("Kotlin x", "ChanAB"))
        assertTrue("ChanAB is not ChanA", o.contains("Kotlin x"))
    }
    @Test fun hideChannelIsCaseInsensitive() { // my reading of norm(); RED would mean case matters
        val o = run(Config(hideChannels = listOf("chana"), showKeywords = listOf("kotlin")), kotlinOnA)
        assertFalse(o.contains("Kotlin tips"))
    }
    @Test fun exemptShowSkipsOnlyTheShowOnlyHalf() { // library/channel page: hide channel still applies
        FilterConfig.update(Config(hideChannels = listOf("ChanA"), showKeywords = listOf("kotlin")))
        val o = JsonFilter.process("""{"contents":[$cookOnA,$cookOnC]}""", exemptShow = true)
        assertFalse("hidden channel still hidden", o.contains("Cooking pho")); assertTrue("non-matching kept when exempt", o.contains("Cooking soup"))
    }
}
