package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/** NFKD folding + Unicode-whitespace collapsing (parity with injection.js norm). */
class UnicodeFoldingTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun m(kw: String, text: String) = JsonFilter.Kw(kw).matches(JsonFilter.norm(text))

    @Test fun nbspAndUnicodeSpacesCollapse() {
        assertEquals("lap trinh", JsonFilter.norm("lập trình"))
        assertEquals("a b c d", JsonFilter.norm("a b c d")) // thin/em/figure spaces
        assertTrue(m("lap trinh", "lập trình"))
        assertTrue(m("nhac tre", "nhac tre"))
    }

    @Test fun fullWidthAndCircledFoldToAscii() {
        assertTrue(m("hot", "ＨＯＴ ｔｒｅｎｄｉｎｇ"))
        assertTrue(m("=hot", "ⒽⓄⓉ"))
        assertTrue(m("trending", "ＨＯＴ ｔｒｅｎｄｉｎｇ"))
    }

    @Test fun mathStyledLettersFoldToAscii() {
        assertTrue(m("hot", "𝐇𝐎𝐓 new song"))   // mathematical bold
        assertTrue(m("=hot", "𝐡𝐨𝐭"))
        assertTrue(m("hot", "ℍ𝕆𝕋"))             // double-struck
    }

    @Test fun ligaturesAndSuperSubscriptsFold() {
        assertTrue(m("final", "ﬁnal fantasy"))   // ﬁ ligature
        assertTrue(m("flow", "ﬂow state"))
        assertTrue(m("x2", "x² math"))           // superscript two
        assertTrue(m("=1", "①"))                 // wait: ① folds to 1
    }

    @Test fun plainVietnameseUnaffectedByNfkd() {
        assertEquals("nhac tre hay nhat", JsonFilter.norm("Nhạc Trẻ Hay Nhất"))
        /* Re-pinned for the owner's rule of 2026-12-17: an accented keyword matches its own accents only, so "=nhạc" no
           longer matches the unaccented "hay nhac hot"; the unaccented keyword still folds every variant, which the
           next line keeps. */
        assertFalse(m("=nhạc", "hay nhac hot"))
        assertTrue(m("=nhac", "hay nhạc hot"))
        assertFalse(m("=nhac", "nhacxxx"))
    }
}
