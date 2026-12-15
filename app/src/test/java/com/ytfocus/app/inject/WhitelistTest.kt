package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/**
 * Channel whitelist: the name rule and the decision, on the app's own matcher.
 * Same cases as tools/whitelist-match-test.js on the page side, so the two layers cannot drift:
 * case and spacing are ignored, the suffixes " - Topic" and "VEVO" are dropped, an empty name is not a name,
 * a card whose channel cannot be named is not hidden, an empty list hides nothing, and the hide rules still apply.
 */
class WhitelistTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()

    private fun n(s: String) = JsonFilter.norm(s)

    @Test fun nameRuleIgnoresCaseSpacingAndSuffixes() {
        assertEquals(JsonFilter.whiteName("some channel"), JsonFilter.whiteName("  Some   Channel "))
        assertEquals(JsonFilter.whiteName("Blender"), JsonFilter.whiteName("Blender - Topic"))
        assertEquals(JsonFilter.whiteName("Blender"), JsonFilter.whiteName("Blender \u2013 Topic"))
        assertEquals(JsonFilter.whiteName("Drake"), JsonFilter.whiteName("Drake VEVO"))
        assertEquals(JsonFilter.whiteName("khan academy"), JsonFilter.whiteName("Khan Academy - Topic"))
        assertEquals("", JsonFilter.whiteName("   "))
        assertEquals("", JsonFilter.whiteName(" - Topic"))
    }

    @Test fun aChannelOnTheListStaysAndOneOutsideItIsHidden() {
        val b = JsonFilter.Blocker(Config(whitelistOn = true, whitelist = listOf("Blender", "Khan Academy - Topic")))
        assertFalse(b.blocks(n("Blender tutorial"), n("Blender")))
        assertTrue(b.blocks(n("Some video"), n("Cooking with Ann")))
        assertTrue(b.whiteHit)
        assertFalse(b.kwHit)
        assertFalse(b.blocks(n("Algebra"), n("Khan Academy - Topic")))
        assertFalse(b.blocks(n("x"), n("BLENDER")))
    }

    @Test fun aCardWithoutAChannelIsNotHidden() {
        val b = JsonFilter.Blocker(Config(whitelistOn = true, whitelist = listOf("Blender")))
        assertFalse(b.blocks(n("Some video"), ""))
        assertFalse(b.blocks("", ""))
        assertFalse(b.whiteHit)
    }

    @Test fun anEmptyListHidesNothing() {
        val empty = JsonFilter.Blocker(Config(whitelistOn = true, whitelist = emptyList()))
        assertFalse(empty.blocks(n("Some video"), n("Any Channel")))
        val blanks = JsonFilter.Blocker(Config(whitelistOn = true, whitelist = listOf("   ", " - Topic")))
        assertFalse(blanks.blocks(n("Some video"), n("Any Channel")))
    }

    @Test fun offIsExactlyTheOldBehaviour() {
        val b = JsonFilter.Blocker(Config(whitelistOn = false, whitelist = listOf("Blender")))
        assertFalse(b.blocks(n("Some video"), n("Cooking with Ann")))
    }

    @Test fun theHideRulesStillApplyToAWhitelistedChannel() {
        val b = JsonFilter.Blocker(Config(whitelistOn = true, whitelist = listOf("Blender"), keywords = listOf("tutorial")))
        assertTrue(b.blocks(n("Blender tutorial"), n("Blender")))
        assertTrue(b.kwHit)
        assertFalse(b.blocks(n("Blender timelapse"), n("Blender")))
    }

    @Test fun aWhitelistHideIsCountedApartFromAKeywordHide() {
        val b = JsonFilter.Blocker(Config(whitelistOn = true, whitelist = listOf("Blender")))
        assertTrue(b.blocks(n("Cooking"), n("Cooking with Ann")))
        assertTrue(b.whiteHit)
        assertFalse(b.kwHit)
    }

    /* The JSON layer (proxy + PageInjector) only runs when needsJsonFilter says so; a whitelist with no keywords is the one
       case where it is the only rule, and leaving it out made the mode DOM-only. */
    @Test fun theJsonFilterRunsForAWhitelistWithNoKeywords() {
        /* every other reason to run the JSON layer off, so the whitelist is the only one left */
        val off = Config(hideShorts = false, hideMixes = false, hidePlaylist = false, hideInaptShelves = false)
        assertFalse("nothing on at all", off.needsJsonFilter())
        assertTrue("whitelist on with names", off.copy(whitelistOn = true, whitelist = listOf("Blender")).needsJsonFilter())
        assertFalse("whitelist on, empty list", off.copy(whitelistOn = true, whitelist = emptyList()).needsJsonFilter())
        assertFalse("whitelist off", off.copy(whitelistOn = false, whitelist = listOf("Blender")).needsJsonFilter())
    }

    /* A whitelist hide says so in the document the app reads, instead of blaming the keyword filter. */
    @Test fun theCauseNamesTheWhitelist() {
        FilterConfig.update(Config(whitelistOn = true, whitelist = listOf("Blender")))
        val j = """{"contents":[{"videoRenderer":{"title":{"runs":[{"text":"Some video"}]},"ownerText":{"runs":[{"text":"Cooking with Ann"}]}}}]}"""
        val o = org.json.JSONObject(JsonFilter.processChecked(j, exemptShow = false, markRemoved = true).text)
        assertTrue("one item cut", o.optInt("ytfRemoved") > 0)
        assertEquals("whitelist", o.optString("ytfRemovedCause"))
        FilterConfig.update(Config(whitelistOn = true, whitelist = listOf("Blender"), keywords = listOf("some")))
        val both = org.json.JSONObject(JsonFilter.processChecked(j, exemptShow = false, markRemoved = true).text)
        assertEquals("kw+whitelist", both.optString("ytfRemovedCause"))
        FilterConfig.update(Config())
    }
}
