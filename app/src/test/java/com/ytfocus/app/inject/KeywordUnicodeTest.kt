package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test
import java.text.Normalizer

class KeywordUnicodeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    /* raw text, so the matcher builds both forms like the page does */
    private fun m(kw: String, text: String) = JsonFilter.Kw(kw).matches(text)
    /* Invariant since the owner's rule of 2026-12-17: an UNACCENTED keyword folds every variant (line 1), an ACCENTED
       keyword keeps its own accents and therefore does not match unaccented text (lines 2-4, re-pinned from true). The
       negative at the end catches anyone who folds accents back on. */
    @Test fun vietnameseToneMarksIgnored() {
        assertTrue(m("nhac tre", "Nhạc Trẻ Hay Nhất"))
        assertFalse(m("nhạc trẻ", "NHAC TRE 2026"))
        assertFalse(m("ĐỜN", "don ca tai tu"))
        assertFalse(m("đường", "Duong ve nha"))
        assertFalse("an accented keyword must not match the unaccented text", m("nhạc", "nhac"))
        assertTrue("case alone must not matter", m("nhạc", "NHẠC 2026"))
    }
    @Test fun nfdAndNfcInputEquivalent() {
        val nfc = Normalizer.normalize("Việt Nam", Normalizer.Form.NFC)
        val nfd = Normalizer.normalize("Việt Nam", Normalizer.Form.NFD)
        assertEquals(JsonFilter.norm(nfc), JsonFilter.norm(nfd))
        assertEquals("viet nam", JsonFilter.norm(nfd))
    }
    @Test fun upperLowerAndDottedI() {
        assertTrue(m("istanbul", "İSTANBUL tour"))
        assertTrue(m("STRASSE", "strasse map"))
    }
    @Test fun exactModeNeedsWordBoundariesWithUnicode() {
        assertFalse("accented keyword keeps its accents", m("=nhạc", "hay nhac hot"))
        assertTrue(m("=nhạc", "hay nhạc hot"))
        assertFalse(m("=nhac", "nhacxxx"))
        assertFalse(m("=nhac", "anhac"))
        assertTrue(m("=nhac", "(nhac)"))
    }
    @Test fun regexMetacharactersAreLiteral() {
        assertTrue(m("=c++", "learn c++ today"))
        assertFalse(m("=a.b", "axb"))
        assertTrue(m("a.b", "x a.b y"))
        assertTrue(m("(test", "foo (test bar"))
    }
    @Test fun startsWithMode() {
        assertTrue(m("^nhac", "Nhạc vàng"))
        assertFalse(m("^nhac", "hay nhac"))
    }
    @Test fun whitespaceCollapsed() {
        assertTrue(m("nhac   tre", "nhac \t\n tre"))
    }
    @Test fun veryLongKeywordIsFastAndSafe() {
        val long = "a".repeat(20000)
        val t0 = System.nanoTime()
        assertFalse(m("=$long", "a".repeat(19999)))
        assertTrue(m(long, "x" + long + "y"))
        assertTrue("slow: ${(System.nanoTime() - t0) / 1_000_000}ms", (System.nanoTime() - t0) < com.ytfocus.app.Slow.ms(8_000) * 1_000_000L)
    }
    /* An empty phrase would "contain"-match everything, so callers must skip it
       (JsonFilter.process does; see JsonFilterTest.emptyPhraseKeywordsBlockNothing). */
    @Test fun blankKeywordHasEmptyPhrase() {
        assertTrue(JsonFilter.Kw("   ").phrase.isEmpty())
        assertTrue(JsonFilter.Kw("=").phrase.isEmpty())
        assertTrue(JsonFilter.Kw("^").phrase.isEmpty())
    }
}
