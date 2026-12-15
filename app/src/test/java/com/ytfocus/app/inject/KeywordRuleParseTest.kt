package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The line syntax itself: which marker makes which mode, what the parser drops, and the limits a line has to respect.
 * Matching behaviour is in KeywordRuleVectorsTest; the editor's warnings are in KeywordLintRegexTest.
 */
class KeywordRuleParseTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private fun kw(line: String, scope: String = "", word: Boolean = false, regex: Boolean = true, viIy: Boolean = false) =
        JsonFilter.Kw(line, scope, word, regex, viIy)

    @Test fun modesFromTheMarkers() {
        assertEquals(0, kw("game").mode)          // contains
        assertEquals(1, kw("=game").mode)         // whole word
        assertEquals(2, kw("^game").mode)         // starts with
        assertEquals(3, kw("re:^game").mode)      // regular expression
        assertEquals("the marker is not part of the phrase", "game", kw("=game").phrase)
        assertEquals("^ marker", "game", kw("^game").phrase)
        assertEquals("~ marker", "game", kw("~game").phrase)
        assertEquals("~ is a contains rule", 0, kw("~game").mode)
    }

    @Test fun wholeWordBoxTurnsPlainLinesIntoWordRules() {
        assertEquals(1, kw("game", word = true).mode)
        assertEquals(0, kw("~game", word = true).mode)   // the escape back to a substring rule
        assertEquals(1, kw("=game", word = true).mode)
        assertEquals(2, kw("^game", word = true).mode)   // the other markers still win
    }

    @Test fun aLineTheMatcherCannotUseIsDisabled() {
        assertFalse("empty", kw("").enabled)
        assertFalse("only a marker", kw("=").enabled)
        assertFalse("blank after normalisation", kw("\u200B").enabled)
        assertTrue(kw("x").enabled)
    }

    @Test fun regexLines() {
        val good = kw("re:^top \\d+")
        assertTrue(good.enabled)
        assertEquals(3, good.mode)
        assertEquals("the pattern is kept as typed", "^top \\d+", good.phrase)
        assertFalse("invalid pattern", kw("re:[").enabled)
        assertFalse("nested quantifier", kw("re:(a+)+$").enabled)
        assertFalse("backreference", kw("re:(a)\\1").enabled)
        assertFalse("longer than the pattern cap", kw("re:" + "a".repeat(KeywordRule.MAX_REGEX_PATTERN + 1)).enabled)
        assertFalse("the box switch is off", kw("re:^top", regex = false).enabled)
    }

    @Test fun regexIsNotNormalisedAndTheTextIs() {
        val k = kw("re:nhac")
        assertTrue(k.matches(JsonFilter.norm("Nhạc Trẻ")))
        assertFalse(k.matches(JsonFilter.norm("Nhạc".repeat(200) + "x")))   // over MAX_REGEX_TEXT: not run
    }

    @Test fun scopesComeFromTheLinesAbove() {
        val rules = KeywordRule.parseLines(listOf("#@Channel A", "prank", "#@Channel B", "asmr", "#@", "game"))
        assertEquals(3, rules.size)
        assertEquals("prank belongs to Channel A", "channel a", rules[0].scope)
        assertEquals("asmr belongs to Channel B", "channel b", rules[1].scope)
        assertEquals("after a bare #@ the rules are global again", "", rules[2].scope)
    }

    @Test fun scopeLinesAreNotRules() {
        assertTrue(KeywordRule.parseLines(listOf("#@Channel A")).isEmpty())
        assertEquals("channel a", KeywordRule.scopeOf("#@ Channel A"))
        assertNull("an ordinary line is not a scope", KeywordRule.scopeOf("channel a"))
        assertEquals("", KeywordRule.scopeOf("#@"))
    }

    @Test fun regexRulesAreCapped() {
        val many = (1..KeywordRule.MAX_REGEX_RULES + 5).map { "re:^a$it" }
        assertEquals(KeywordRule.MAX_REGEX_RULES, KeywordRule.parseLines(many).size)
        val mixed = many + listOf("plain")
        assertEquals("a literal line still gets in", KeywordRule.MAX_REGEX_RULES + 1, KeywordRule.parseLines(mixed).size)
    }

    @Test fun hashIsAKeywordAndOnlyHashAtIsAScope() {
        val rules = KeywordRule.parseLines(listOf("#shorts", "#@Channel A", "#hashtag"))
        assertEquals(2, rules.size)
        assertEquals("#shorts", rules[0].phrase)
        assertEquals("channel a", rules[1].scope)
    }

    @Test fun exclusionsKeepTheirOwnModes() {
        val k = kw("game !nba !=fifa")
        assertTrue(k.matches(JsonFilter.norm("game tonight")))
        assertFalse(k.matches(JsonFilter.norm("game nba")))
        assertFalse(k.matches(JsonFilter.norm("game fifa")))
        assertTrue("!=fifa is a whole word", k.matches(JsonFilter.norm("game fifax")))
    }

    @Test fun unsafePatternsAreRefused() {
        assertTrue(KeywordRule.isUnsafe("(a+)+$"))
        assertTrue(KeywordRule.isUnsafe("(a*)*"))
        assertTrue(KeywordRule.isUnsafe("(a)\\1"))
        assertFalse(KeywordRule.isUnsafe("^top [0-9]+$"))
        assertFalse(KeywordRule.isUnsafe("(ab)+c"))
    }

    @Test fun patternIssueNamesTheProblem() {
        assertEquals(KeywordRule.Issue.INVALID_PATTERN, KeywordRule.patternIssue("["))
        assertEquals(KeywordRule.Issue.UNSAFE_PATTERN, KeywordRule.patternIssue("(a+)+"))
        assertEquals(KeywordRule.Issue.TOO_MANY_PATTERNS, KeywordRule.patternIssue("^a", KeywordRule.MAX_REGEX_RULES))
        assertNull(KeywordRule.patternIssue("^a", KeywordRule.MAX_REGEX_RULES - 1))
    }
}
