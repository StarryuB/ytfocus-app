package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Test

/** Written, NOT run (gradle paused). Pairs with tests/dom-regression/html-splice-test.mjs. */
class SpliceBomTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val p = "<style id=\"ytf-css\"></style>"

    @Test fun bomKeepsFirstAndDoctypeStaysBeforePayloadWithoutHeadClose() {
        assertEquals("\uFEFF<!doctype html>" + p + "<html><body>b</body></html>", PageInjector.splice("\uFEFF<!doctype html><html><body>b</body></html>", p))
    }

    @Test fun commentBeforeDoctypeDoesNotPushPayloadAhead() {
        assertEquals("<!-- c --><!doctype html>" + p + "<html><body>b</body></html>", PageInjector.splice("<!-- c --><!doctype html><html><body>b</body></html>", p))
    }

    @Test fun noDoctypeBomStaysFirst() {
        assertEquals("\uFEFF" + p + "<body>x", PageInjector.splice("\uFEFF<body>x", p))
    }

    @Test fun headCloseInsideXmpIframeNoembedIsData() {
        for (t in listOf("xmp", "iframe", "noembed", "noframes")) {
            val h = "<!doctype html><html><body><$t></head></$t></body></html>"
            assertEquals(t, "<!doctype html>" + p + "<html><body><$t></head></$t></body></html>", PageInjector.splice(h, p))
        }
    }

    @Test fun doubleEscapedScriptKeepsHeadCloseAsData() {
        val h = "<!doctype html><html><head><script><!--<script>var a=1;</script>\"</head>\";</script></head><body></body></html>"
        val i = PageInjector.headClose(h)
        assertEquals(h.lastIndexOf("</head>"), i)
    }

    @Test fun plainEscapeStillEndsAtFirstScriptEnd() {
        val h = "<head><script>var a=\"<!--\";</script></head>"
        assertEquals(h.lastIndexOf("</head>"), PageInjector.headClose(h))
    }
}
