package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * norm() folds accents on Latin/Greek/Cyrillic only. In Hangul, kana and Thai/Indic scripts the
 * decomposed marks are part of the letter, so stripping them makes different words collide.
 */
class KwScriptFoldTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun m(kw: String, text: String) = JsonFilter.Kw(kw).matches(JsonFilter.norm(text))

    @Test fun hangulSyllableDoesNotMatchLongerSyllable() {
        assertEquals(false, m("하", "한국 여행"))
        assertEquals(true, m("한", "한국 여행"))
        assertEquals(false, m("=하", "한국 여행"))
    }
    @Test fun kanaVoicingIsKept() {
        assertEquals(false, m("か", "がっこう"))
        assertEquals(true, m("が", "がっこう"))
        assertEquals(false, m("=は", "ばか"))
    }
    @Test fun thaiVowelMarksAreKept() {
        assertEquals(false, m("=ห", "หู"))
        assertEquals(true, m("=หู", "หู ใหญ่"))
    }
    @Test fun latinAccentsStillFold() {
        assertEquals(true, m("cafe", "Café du monde"))
        assertEquals(true, m("bong da", "Bóng Đá hôm nay"))
        assertEquals(true, m("=game", "g\u0336a\u0336m\u0336e\u0336 night"))
        assertEquals("nhac", JsonFilter.norm("NHẠC"))
    }
}
