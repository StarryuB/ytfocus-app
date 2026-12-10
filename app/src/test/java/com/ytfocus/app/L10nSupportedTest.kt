package com.ytfocus.app

import org.junit.Assert.assertEquals
import org.junit.Test

/** coverage-next-5: L10n.supported (private -> internal, visibility only): only "vi" survives, everything else
    reads as English (a damaged stored value must not pick a missing resource). */
class L10nSupportedTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun supported_onlyViOrEnglish() {
        assertEquals("vi", L10n.supported("vi"))
        assertEquals("en", L10n.supported("en"))
        assertEquals("en", L10n.supported(null))
        assertEquals("en", L10n.supported("fr"))
        assertEquals("en", L10n.supported(""))
        assertEquals("en", L10n.supported("VI"))
    }
}
