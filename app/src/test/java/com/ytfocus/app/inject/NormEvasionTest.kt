package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

class NormEvasionTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun m(kw: String, text: String) = JsonFilter.Kw(kw).matches(JsonFilter.norm(text))
    @Test fun ethLookalikeMatchesD() {
        assertTrue(m("bong da", "bóng \u00F0á hôm nay"))
        assertTrue(m("=dota", "\u00D0ota 2 highlights"))
    }
    @Test fun invisibleCharsDoNotEvadeFilter() {
        assertTrue(m("minecraft", "Mine\u200Bcraft survival"))
        assertTrue(m("minecraft", "Mine\u00ADcraft survival"))
        assertTrue(m("=game", "ga\u200Dme night"))
    }
    @Test fun normalTextUnchanged() {
        assertEquals("bong da", JsonFilter.norm("Bóng Đá"))
    }
}
