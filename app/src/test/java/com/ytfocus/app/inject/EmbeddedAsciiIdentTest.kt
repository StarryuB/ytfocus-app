package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Written, NOT run (gradle paused). Pairs with tests/dom-regression/tail-literal-test.mjs. */
class EmbeddedAsciiIdentTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    /** The streaming relay reads the held bytes as ISO-8859-1: "\u00A0" is C2 A0 there and C2 looks like a letter. */
    private fun latin1(s: String) = String(s.toByteArray(Charsets.UTF_8), Charsets.ISO_8859_1)

    @Test fun nbspAfterNameStillCountsAsAssignmentInByteView() {
        val html = latin1("var ytInitialData\u00A0= {\"n\":1};")
        assertEquals(-1, EmbeddedJson.firstAssignment(html, "ytInitialData"))
        assertTrue(EmbeddedJson.firstAssignment(html, "ytInitialData", asciiIdent = true) >= 0)
    }

    @Test fun symbolBeforeNameStillCountsAsAssignmentInByteView() {
        val html = latin1("var \u2AAAytInitialData = {\"n\":1};")
        assertTrue(EmbeddedJson.firstAssignment(html, "ytInitialData", asciiIdent = true) >= 0)
    }

    @Test fun plainTextIsUnchanged() {
        assertTrue(EmbeddedJson.firstAssignment("var ytInitialData = {\"n\":1};", "ytInitialData") >= 0)
        assertEquals(-1, EmbeddedJson.firstAssignment("var myytInitialData = {};", "ytInitialData", asciiIdent = true))
    }
}
