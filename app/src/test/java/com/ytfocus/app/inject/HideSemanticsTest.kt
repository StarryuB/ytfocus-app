package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/**
 * lane/hide-semantics. Pins what hideChannels / showChannels do TODAY (JsonFilter.Blocker) against README ("channels (whole words in the channel name:
 * "TED" also matches "TED-Ed" and "TED Talks")", "Case and accents are ignored"). Blocker.blocks(norm(title), norm(channel)) is the unit; one end-to-end
 * test goes through JsonFilter.process. Channel entries are rewritten to Kw("=" + entry.trim().trimStart('=', '^')): ALWAYS whole-word, a leading "=" or "^"
 * is dropped (so "^ted" is NOT starts-with for a channel, unlike a keyword line; README does not say so). A channel entry never matches the title.
 * Predicted by reading: all PASS (pins, no RED). The README/code mismatches found are listed in the report, not asserted as RED because the README is
 * silent on them. NOT COMPILED, NOT RUN.
 */
class HideSemanticsTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun hide(vararg c: String) = JsonFilter.Blocker(Config(hideChannels = c.toList(), hideShorts = false, hideMixes = false, hidePlaylist = false))
    private fun show(vararg c: String) = JsonFilter.Blocker(Config(showChannels = c.toList(), hideShorts = false, hideMixes = false, hidePlaylist = false))
    private fun blocked(b: JsonFilter.Blocker, channel: String, title: String = "Some title") = b.blocks(JsonFilter.norm(title), JsonFilter.norm(channel))

    // ---- whole word, not contains
    @Test fun readmeExampleTedMatchesTedEdAndTedTalks() {
        val b = hide("TED")
        assertTrue(blocked(b, "TED")); assertTrue(blocked(b, "TED-Ed")); assertTrue(blocked(b, "TED Talks"))
    }
    @Test fun aChannelEntryIsNotAContainsMatch() {
        val b = hide("TED")
        assertFalse(blocked(b, "TEDx Talks")); assertFalse(blocked(b, "Wasted")); assertFalse(blocked(b, "Fireship"))
    }
    @Test fun aChannelEntryNeverMatchesTheTitle() {
        assertFalse(blocked(hide("TED"), "Fireship", "TED talk about TED"))
    }
    @Test fun anApostropheOrPunctuationIsAWordBoundary() {
        val b = hide("ted")
        assertTrue(blocked(b, "Ted's channel")); assertTrue(blocked(b, "Best of (Ted)"))
    }
    @Test fun aMultiWordEntryIsAPhraseOfWholeWords() {
        val b = hide("Linus Tech")
        assertTrue(blocked(b, "Linus Tech Tips")); assertFalse(blocked(b, "Linus Techs")); assertFalse(blocked(b, "Linus  Other Tech"))
    }
    @Test fun digitsAreWordCharacters() {
        val b = hide("ted")
        assertFalse(blocked(b, "Ted2")); assertTrue(blocked(b, "Ted 2"))
    }

    // ---- case, accents, Unicode, whitespace
    @Test fun caseIsIgnoredBothWays() { assertTrue(blocked(hide("ted"), "TED TALKS")); assertTrue(blocked(hide("TED"), "ted talks")) }
    @Test fun vietnameseAccentsAndDFold() {
        assertTrue(blocked(hide("den vau"), "Đen Vâu")); assertTrue(blocked(hide("Đen Vâu"), "den vau"))
        assertTrue(blocked(hide("son tung"), "Sơn Tùng M-TP"))
    }
    @Test fun decomposedAndComposedFormsAreTheSame() {
        assertTrue(blocked(hide("caf\u00e9"), "Cafe de Paris")); assertTrue(blocked(hide("cafe\u0301"), "CAF\u00c9 Racer"))
    }
    @Test fun fullWidthAndMathStyledLettersFold() {
        assertTrue(blocked(hide("ted"), "\uFF34\uFF25\uFF24 Talks")); assertTrue(blocked(hide("\uFF54\uFF45\uFF44"), "TED"))
    }
    @Test fun noBreakSpaceAndExtraSpacesCollapse() {
        assertTrue(blocked(hide("linus tech"), "Linus\u00A0 Tech Tips")); assertTrue(blocked(hide("  linus   tech  "), "Linus Tech"))
    }
    @Test fun zeroWidthCharactersInTheChannelDoNotEvade() { assertTrue(blocked(hide("ted"), "T\u200BE\u200DD Talks")) }
    @Test fun sharpSFoldsToSs() { assertTrue(blocked(hide("strasse"), "STRA\u00DFE TV")) }

    // ---- entry forms
    @Test fun aLeadingEqualsIsDropped() { assertTrue(blocked(hide("=ted"), "TED Talks")); assertFalse(blocked(hide("=ted"), "TEDx")) }
    @Test fun aLeadingCaretIsDroppedNotStartsWith() {
        val b = hide("^ted")
        assertTrue("^ is whole-word for a channel", blocked(b, "The best TED"))   // a keyword line ^ted would need the text to START with ted
    }
    @Test fun blankAndMarkerOnlyEntriesAreIgnored() {
        val b = hide("", "   ", "=", "^", "= ")
        assertFalse(b.active); assertFalse(blocked(b, "Anything"))
    }
    @Test fun anExclusionInsideAChannelEntryApplies() {
        val b = hide("ted !talks")
        assertTrue(blocked(b, "TED-Ed")); assertFalse(blocked(b, "TED Talks"))
    }
    @Test fun anAtHandleIsNotTheChannelName() {
        /* the channel text of a card is the display name; an "@handle" entry matches only when the handle text is in it */
        assertFalse(blocked(hide("@fireship"), "Fireship"))
        assertTrue(blocked(hide("@fireship"), "Fireship (@fireship)"))
        assertTrue(blocked(hide("fireship"), "@fireship"))
    }
    @Test fun anEmptyChannelNeverMatchesAHideEntry() { assertFalse(blocked(hide("ted"), "")) }

    // ---- keywords also see the channel (README: title or channel name)
    @Test fun aKeywordLineMatchesTheChannelByContainsButAChannelEntryDoesNot() {
        val kw = JsonFilter.Blocker(Config(keywords = listOf("ted"), hideShorts = false, hideMixes = false, hidePlaylist = false))
        assertTrue(kw.blocks(JsonFilter.norm("x"), JsonFilter.norm("TEDx Talks")))
        assertFalse(blocked(hide("ted"), "TEDx Talks"))
    }

    // ---- Show-only channels
    @Test fun showChannelKeepsOnlyMatchingChannels() {
        val b = show("TED")
        assertFalse(blocked(b, "TED-Ed")); assertTrue(blocked(b, "Fireship")); assertTrue(blocked(b, "TEDx Talks"))
    }
    @Test fun showOnlyBlocksACardWithNoChannelText() { assertTrue(blocked(show("TED"), "")) }
    @Test fun hideWinsOverShowOnly() {
        val b = JsonFilter.Blocker(Config(hideChannels = listOf("TED"), showChannels = listOf("TED"), hideShorts = false, hideMixes = false, hidePlaylist = false))
        assertTrue(blocked(b, "TED-Ed"))
    }
    @Test fun showKeywordAndShowChannelAreOred() {
        val b = JsonFilter.Blocker(Config(showKeywords = listOf("kotlin"), showChannels = listOf("TED"), hideShorts = false, hideMixes = false, hidePlaylist = false))
        assertFalse(blocked(b, "Fireship", "Kotlin in 100 Seconds")); assertFalse(blocked(b, "TED-Ed", "Anything")); assertTrue(blocked(b, "Fireship", "Rust"))
    }
    @Test fun exemptShowIgnoresShowChannelsButNotHide() {
        val b = JsonFilter.Blocker(Config(hideChannels = listOf("ads"), showChannels = listOf("TED"), hideShorts = false, hideMixes = false, hidePlaylist = false), exemptShow = true)
        assertFalse(blocked(b, "Fireship")); assertTrue(blocked(b, "Ads Inc"))
    }

    // ---- end to end on a videoRenderer
    @Test fun processHidesAVideoRendererByItsOwnerTextWholeWord() {
        FilterConfig.update(Config(hideChannels = listOf("TED"), hideShorts = false, hideMixes = false, hidePlaylist = false))
        fun v(t: String, c: String) = """{"videoRenderer":{"videoId":"v","title":{"runs":[{"text":"$t"}]},"ownerText":{"runs":[{"text":"$c"}]}}}"""
        val o = JsonFilter.process("""{"contents":{"a":[${v("Hidden one", "TED-Ed")},${v("Kept TEDx", "TEDx Talks")},${v("Kept other", "Fireship")}]}}""")
        JSONObject(o)
        assertFalse(o.contains("Hidden one")); assertTrue(o.contains("Kept TEDx")); assertTrue(o.contains("Kept other"))
    }
}
