package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** lane/fuzz-ytf, paste / IME on the keyword boxes. SYNTHETIC text. Written, NOT yet run (gradle paused). */
class KeywordTextTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun splitsOnUnicodeLineSeparators() {
        assertEquals(listOf("a", "b", "c", "d", "e", "f", "g"), KeywordText.lines("a\u2028b\u2029c\u0085d\u000Be\u000Cf\rg"))
    }
    @Test fun windowsAndOldMacNewlines() { assertEquals(listOf("a", "b", "c"), KeywordText.lines("a\r\nb\rc\n")) }
    @Test fun noBreakAndZeroWidthOnlyLinesAreDropped() { assertEquals(listOf("x"), KeywordText.lines(" \u00A0 \n\u200B\n\uFEFF\n\u202F\nx\n\u2060")) }
    @Test fun trimsNoBreakSpaceAroundAKeyword() { assertEquals(listOf("=game"), KeywordText.lines("\u00A0=game\u00A0")) }
    @Test fun keepsInnerSpacesAndMarkers() { assertEquals(listOf("=game !nba", "^nhạc"), KeywordText.lines("=game !nba\n^nhạc")) }
    @Test fun nulAndLoneSurrogatesDoNotThrow() { KeywordText.lines("a\u0000b\n\uD800\nx"); KeywordText.rawLines("\uDC00") }
    @Test fun hugePasteIsLinear() {
        /* lines() keeps at most MAX_LINES (2000): a paste of any size returns 2000 lines. Linear = 4x the input takes about 4x the time, not 16x. */
        fun ms(n: Int): Long { val s = "kw\u2028".repeat(n); val t = System.nanoTime(); val l = KeywordText.lines(s); assertEquals(KeywordText.MAX_LINES, l.size); return (System.nanoTime() - t) / 1_000_000 }
        ms(50_000)   /* warm-up */
        val small = maxOf(ms(125_000), 20L); val big = ms(500_000)
        assertTrue("500k lines took $big ms, 125k took $small ms", big < com.ytfocus.app.Slow.ms(30_000) && big < small * 30)
    }
    @Test fun rawLinesKeepEmptyLinesForLintNumbers() { assertEquals(listOf("a", "", "b"), KeywordText.rawLines("a\n\nb")) }
}
