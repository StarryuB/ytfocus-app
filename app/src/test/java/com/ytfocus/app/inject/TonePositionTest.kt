package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Vietnamese writes the tone of a diphthong in either place, and both are correct spelling: "hoà"/"hòa",
 * "khoẻ"/"khỏe", "thuỷ"/"thủy". A keyword in one spelling must match a title in the other, both directions.
 *
 * This is not the accent rule and not accent folding: an accented keyword still matches its own accents only, so a
 * different tone still misses, and an unaccented keyword still folds every variant. Owner's decision, 2026-12-17.
 * The page script's tonePos() is the mirror of this, and tools/tone-position-test.js holds both to the same cases.
 */
class TonePositionTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()   /* ProcessStateRulePinTest: every test class carries a deadline */
    private fun m(kw: String, title: String) = JsonFilter.Kw(kw).matches(title)

    @Test fun bothSpellingsFoldToTheSameExactForm() {
        assertEquals(JsonFilter.normExact("hoà"), JsonFilter.normExact("hòa"))
        assertEquals(JsonFilter.normExact("khoẻ"), JsonFilter.normExact("khỏe"))
        assertEquals(JsonFilter.normExact("thuỷ"), JsonFilter.normExact("thủy"))
        assertEquals(JsonFilter.normExact("Hoà Bình"), JsonFilter.normExact("Hòa Bình"))
        assertEquals(JsonFilter.normExact("KHOẺ"), JsonFilter.normExact("KHỎE"))
    }

    @Test fun aKeywordMatchesTheOtherSpellingBothWays() {
        assertTrue(m("hoà bình", "Hòa Bình"))
        assertTrue(m("hòa bình", "Hoà Bình"))
        assertTrue(m("hoà", "HOÀ"))
        assertTrue(m("khoẻ", "khỏe mạnh"))
        assertTrue(m("khỏe", "khoẻ mạnh"))
        assertTrue(m("thuỷ", "thủy tinh"))
        assertTrue(m("thủy", "thuỷ tinh"))
    }

    @Test fun nothingElseMoves() {
        assertFalse("a different tone must still miss", m("thuỷ", "thuý tinh"))
        assertFalse("a different tone must still miss", m("khoẻ", "khoẹ"))
        assertFalse("an accented keyword keeps its accents", m("hoà", "hoa"))
        assertFalse(m("hoà", "hà nội"))
        assertTrue("the unaccented keyword still folds every variant", m("hoa binh", "Hoà Bình"))
        assertTrue(m("thuy tinh", "thuỷ tinh"))
    }
}
