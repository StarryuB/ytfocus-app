package com.ytfocus.app.inject

import com.ytfocus.app.inject.KeywordLint.Issue.*
import org.junit.Assert.assertEquals
import org.junit.Test

class KeywordLintTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun l(s: String) = KeywordLint.lint(s)

    @Test fun cleanLinesHaveNoIssue() {
        for (s in listOf("remix", "=remix", "^nba", "remix !=sĩ", "=game !=nba !of thrones", "remix !sĩ !lofi", "nhạc trẻ", "wow!", "wow! music",
            "", "   ", "!", "remix !", "remix !=", "c++", "=c++ !=c", "đồ họa"))
            assertEquals(s, emptyList<KeywordLint.Issue>(), l(s))
    }
    @Test fun gluedBang() {
        for (s in listOf("remix!sĩ", "remix!=sĩ", "remix !=sĩ!=lofi", "remix !!sĩ", "game!nba", "nhạc!sĩ", "remix\uFF01sĩ"))
            assertEquals(s, listOf(GLUED_BANG), l(s))
    }
    @Test fun gluedBangUnicodeAndFullWidth() {
        assertEquals(listOf(GLUED_BANG), l("remix\uFF01\uFF1Dsĩ"))
        assertEquals(emptyList<KeywordLint.Issue>(), l("remix \uFF01sĩ"))
        assertEquals(emptyList<KeywordLint.Issue>(), l("remix\u00a0!sĩ"))
        assertEquals(emptyList<KeywordLint.Issue>(), l("remix\t!sĩ"))
    }
    @Test fun exclusionOnly() {
        for (s in listOf("!sĩ", "!=remix", " !sĩ", "! sĩ", "!sĩ !lofi", "\uFF01sĩ"))
            assertEquals(s, listOf(EXCLUSION_ONLY), l(s))
    }
    @Test fun doubleMarker() {
        for (s in listOf("^^nba", "^=nba", "=^nba", "==nba", "^=nba !=draft"))
            assertEquals(s, listOf(DOUBLE_MARKER), l(s))
        assertEquals(emptyList<KeywordLint.Issue>(), l("^ =nba"))
        assertEquals(emptyList<KeywordLint.Issue>(), l("nba ^x"))
        assertEquals(emptyList<KeywordLint.Issue>(), l("remix !^x"))
    }
    @Test fun severalIssuesOnOneLine() {
        assertEquals(listOf(GLUED_BANG, DOUBLE_MARKER), l("^^nba!draft"))
    }
    @Test fun lintTextReportsLineNumbersCountingBlanks() {
        val text = "remix\n\nremix!sĩ\n!sĩ\n^^nba"
        assertEquals(listOf(3 to GLUED_BANG, 4 to EXCLUSION_ONLY, 5 to DOUBLE_MARKER), KeywordLint.lintText(text))
    }
    /* every flagged line really behaves the way the warning says */
    @Test fun flaggedLinesBehaveAsWarned() {
        assertEquals("glued bang is plain text", false, JsonFilter.Kw("remix!sĩ").matches(JsonFilter.norm("remix sĩ")))
        assertEquals(true, JsonFilter.Kw("remix!sĩ").matches(JsonFilter.norm("remix!sĩ")))
        for (s in listOf("!sĩ", "!=remix")) assertEquals(s + " matches nothing", false, JsonFilter.Kw(s).matches(JsonFilter.norm("remix sĩ")))
        assertEquals(false, JsonFilter.Kw("^^nba").matches(JsonFilter.norm("nba finals")))
        assertEquals(true, JsonFilter.Kw("^^nba").matches(JsonFilter.norm("^nba finals")))
    }
}
