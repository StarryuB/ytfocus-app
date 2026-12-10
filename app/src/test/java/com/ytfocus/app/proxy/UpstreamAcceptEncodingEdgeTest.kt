package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test

/* Edge cases of the Accept-Encoding choice (review of 1.34). Anything the proxy rewrites must stay gzip/identity. */
class UpstreamAcceptEncodingEdgeTest {
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    private val SAFE = "gzip, identity"
    private fun ae(line: String, vararg h: String) = Http1.upstreamAcceptEncoding(line, h.toList())

    @Test fun everyPassThroughDestKeepsBrowserList() {
        for (d in listOf("script", "style", "image", "font", "audio", "video", "track"))
            assertEquals(d, "gzip, br", ae("GET /a HTTP/1.1", "Accept-Encoding: gzip, br", "Sec-Fetch-Dest: $d"))
    }
    @Test fun rewrittenOrUnknownDestsStayGzip() {
        for (d in listOf("document", "iframe", "frame", "embed", "object", "empty", "manifest", "worker", "serviceworker", "sharedworker", "websocket", "report", "audioworklet", "paintworklet", "xslt", "fencedframe", ""))
            assertEquals("dest='$d'", SAFE, ae("GET /a HTTP/1.1", "Accept-Encoding: gzip, br", "Sec-Fetch-Dest: $d"))
    }
    @Test fun youtubeiWinsOverPassThroughDestForEveryMethod() {
        for (m in listOf("GET", "POST", "OPTIONS"))
            assertEquals(m, SAFE, ae("$m /youtubei/v1/browse?x=1 HTTP/1.1", "Accept-Encoding: br", "Sec-Fetch-Dest: script"))
    }
    @Test fun youtubeiLookalikesAreNotMistaken() {
        /* "/youtubei/" is matched anywhere in the request line, so a pass-through dest with it in the query is conservatively gzip */
        assertEquals(SAFE, ae("GET /x?u=/youtubei/v1 HTTP/1.1", "Accept-Encoding: br", "Sec-Fetch-Dest: script"))
        /* no trailing slash, other prefix: a normal script */
        assertEquals("br", ae("GET /youtubeix/a.js HTTP/1.1", "Accept-Encoding: br", "Sec-Fetch-Dest: script"))
        assertEquals("br", ae("GET /s/youtubei.js HTTP/1.1", "Accept-Encoding: br", "Sec-Fetch-Dest: script"))
    }
    @Test fun destIsMatchedCaseInsensitivelyAndTrimmed() {
        assertEquals("br", ae("GET /a.js HTTP/1.1", "Accept-Encoding: br", "Sec-Fetch-Dest:   SCRIPT  "))
        assertEquals("br", ae("GET /a.js HTTP/1.1", "Accept-Encoding: br", "SEC-FETCH-DEST: Script"))
    }
    @Test fun blankBrowserAcceptEncodingFallsBack() {
        assertEquals(SAFE, ae("GET /a.js HTTP/1.1", "Accept-Encoding:    ", "Sec-Fetch-Dest: script"))
        assertEquals(SAFE, ae("GET /a.js HTTP/1.1", "Accept-Encoding:", "Sec-Fetch-Dest: image"))
    }
    @Test fun browserValueIsTrimmedNotRewritten() {
        assertEquals("gzip, deflate, br, zstd", ae("GET /a.js HTTP/1.1", "Accept-Encoding:   gzip, deflate, br, zstd  ", "Sec-Fetch-Dest: font"))
    }
    @Test fun rangeRequestsOnMediaKeepBrowserList() {
        assertEquals("identity;q=1", ae("GET /videoplayback?x=1 HTTP/1.1", "Accept-Encoding: identity;q=1", "Range: bytes=0-", "Sec-Fetch-Dest: video"))
    }
    @Test fun twoDestHeadersTakeTheFirst() {
        assertEquals("br", ae("GET /a.js HTTP/1.1", "Accept-Encoding: br", "Sec-Fetch-Dest: script", "Sec-Fetch-Dest: document"))
    }
    @Test fun malformedRequestLineDoesNotThrow() {
        assertEquals(SAFE, ae("", "Accept-Encoding: br"))
        assertEquals(SAFE, ae("GARBAGE", "Accept-Encoding: br"))
        assertEquals("br", ae("GET", "Accept-Encoding: br", "Sec-Fetch-Dest: script"))
    }
}
