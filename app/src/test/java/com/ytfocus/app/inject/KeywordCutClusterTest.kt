package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** lane/ime-edge3: the 200-character cut must not split a letter from its combining marks (NFD Vietnamese) or an emoji ZWJ sequence; control and format characters alone are not a keyword. SYNTHETIC text. */
class KeywordCutClusterTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val a199 = "a".repeat(199)

    @Test fun nfdLetterAtTheLimitIsDroppedWhole() {
        /* e + U+0323 + U+0302 is one letter (ệ in NFD); code point 200 is the e, the marks are 201 and 202 */
        val l = KeywordText.lines(a199 + "e\u0323\u0302")
        assertEquals(listOf(a199), l)
    }
    @Test fun nfdLetterThatFitsIsKept() {
        val s = "a".repeat(197) + "e\u0323\u0302"
        assertEquals(listOf(s), KeywordText.lines(s))
        assertFalse(KeywordText.overLimit(s))
    }
    @Test fun overLimitStillSeesTheCut() { assertEquals(true, KeywordText.overLimit(a199 + "e\u0323\u0302")) }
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
