package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/** A page whose head has no closing tag (legal HTML) must not get the payload ahead of the doctype: that flips the page into quirks mode. */
class SpliceDoctypeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val p = "<style id=\"ytf-css\">x{}</style>\n"

    @Test fun noHeadCloseKeepsDoctypeFirst() {
        val out = PageInjector.splice("<!DOCTYPE html><html><body>hi</body></html>", p)
        assertTrue("doctype must stay first: $out", out.startsWith("<!DOCTYPE html>"))
        assertTrue(out.contains(p))
    }

    @Test fun leadingWhitespaceAndLowercaseDoctype() {
        val out = PageInjector.splice("\n <!doctype html>\n<body>x", p)
        assertTrue(out.trimStart().startsWith("<!doctype html>"))
        assertTrue(out.contains(p))
    }

    @Test fun noDoctypeStillPrepends() {
        assertEquals(p + "<body>x</body>", PageInjector.splice("<body>x</body>", p))
    }

    @Test fun normalHeadUnchanged() {
        assertEquals("<html><head><title>t</title>" + p + "</head><body></body></html>", PageInjector.splice("<html><head><title>t</title></head><body></body></html>", p))
    }
}
