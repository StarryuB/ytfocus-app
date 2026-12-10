package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test

/* lane/proxy-slow5: the br-skip warning says what we asked the origin for, so "it ignored our gzip-only ask" and "we never asked" can be told apart in a log. */
class BrSkipLogTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun lineCarriesTheAcceptEncodingWeSentUpstream() {
        val m = Http1.brSkipMessage("www.youtube.com", "/youtubei/v1/browse?x=1", "br", "application/json", "gzip, identity")
        assertTrue(m, m.startsWith("br-skip: www.youtube.com /youtubei/v1/browse?x=1 not rewritten"))
        assertTrue(m, m.contains("content-encoding=br")); assertTrue(m, m.contains("content-type=application/json"))
        assertTrue(m, m.contains("asked=gzip, identity"))
    }
    @Test fun nullEncodingAndEmptyAskAreShownNotDropped() {
        val m = Http1.brSkipMessage("h", "/p", null, "text/html", "")
        assertTrue(m, m.contains("content-encoding=null")); assertTrue(m, m.contains("asked=<empty>"))
    }
    @Test fun askedValueIsTheSameFunctionTheRelayUsesForTheRequest() {
        val asked = Http1.upstreamAcceptEncoding("POST /youtubei/v1/next HTTP/1.1", listOf("Accept-Encoding: br, gzip", "Sec-Fetch-Dest: script"))
        assertEquals("gzip, identity", asked)
        assertTrue(Http1.brSkipMessage("www.youtube.com", "/youtubei/v1/next", "zstd", "application/json", asked).endsWith("asked=gzip, identity"))
    }
}
