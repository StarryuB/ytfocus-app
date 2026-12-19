package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** lane/ime-edge3: the 200-character cut must not split a letter from its combining marks (NFD Vietnamese) or an emoji ZWJ sequence; control and format characters alone are not a keyword. SYNTHETIC text. */
class KeywordCutClusterTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val a199 = "a".repeat(199)

    /* Re-pinned 2026-12-19 with NFC at the box's entry: e + U+0323 + U+0302 IS one letter, and NFC composes it to ệ,
       so the line is 200 code points and fits whole. The rule this row was written for (the cut never splits a letter
       from its marks) still holds, on a cluster NFC cannot compose: a + U+0301 + U+0323 stays "á" + U+0323. */
    @Test fun composedLetterAtTheLimitFitsWhole() {
        assertEquals(listOf(a199 + "\u1ec7"), KeywordText.lines(a199 + "e\u0323\u0302"))
    }
    @Test fun letterNfcCannotComposeIsStillDroppedWhole() {
        val l = KeywordText.lines(a199 + "a\u0301\u0323")
        assertEquals(listOf(a199), l)
    }
    /* Re-pinned 2026-12-19 with NFC at the box's entry: the line fits, and what is stored is the composed spelling of it. */
    @Test fun nfdLetterThatFitsIsKept() {
        val s = "a".repeat(197) + "e\u0323\u0302"
        assertEquals(listOf("a".repeat(197) + "\u1ec7"), KeywordText.lines(s))
        assertFalse(KeywordText.overLimit(s))
    }
    @Test fun overLimitStillSeesTheCut() { assertEquals(true, KeywordText.overLimit(a199 + "a\u0301\u0323")) }
    /* A PDF or a web page can hand the box NFD text. The cap counts code points, so the same visible line was cut (and
       called over the limit) only because it arrived decomposed: "Tiếng Việt" x14 is 153 code points in NFC, 209 in NFD. */
    @Test fun decomposedPasteIsMeasuredLikeItsComposedTwin() {
        val nfc = "Ti\u1ebfng Vi\u1ec7t ".repeat(14).trim()
        val nfd = java.text.Normalizer.normalize(nfc, java.text.Normalizer.Form.NFD)
        assertEquals(153, nfc.codePointCount(0, nfc.length))
        assertEquals(209, nfd.codePointCount(0, nfd.length))
        assertEquals(listOf(nfc), KeywordText.lines(nfd))
        assertEquals(KeywordText.lines(nfc), KeywordText.lines(nfd))
        assertEquals(nfc, KeywordText.line(nfd))
        assertEquals(false, KeywordText.overLimit(nfd))
        assertEquals(KeywordText.overLimit(nfc), KeywordText.overLimit(nfd))
    }
    @Test fun decomposedLinesDedupeWithTheirComposedTwin() {
        val nfc = "Ti\u1ebfng Anh"
        val nfd = java.text.Normalizer.normalize(nfc, java.text.Normalizer.Form.NFD)
        assertEquals(listOf(nfc), KeywordText.dedupe(KeywordText.lines(nfc + "\nTI\u1ebeNG ANH\n" + nfd)))
    }
    @Test fun zwjFamilyAtTheLimitIsDroppedWhole() {
        val family = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67"
        val a198 = "a".repeat(198)
        assertEquals(listOf(a198), KeywordText.lines(a198 + family))
    }
    @Test fun skinToneModifierIsNotSplit() {
        val a199b = "a".repeat(199)
        assertEquals(listOf(a199b), KeywordText.lines(a199b + "\uD83D\uDC4D\uD83C\uDFFD"))
    }
    @Test fun controlAndFormatOnlyLinesAreDropped() {
        assertEquals(listOf("x"), KeywordText.lines("\u0007\n\u200D\n\u202A\u202C\n\u00AD\nx\n\u007F"))
    }
}
