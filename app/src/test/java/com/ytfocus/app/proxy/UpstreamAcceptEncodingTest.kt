package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test

/* Why: through the proxy the player script arrives as gzip (543 KB decoded, ~11% more bytes than the br the browser gets
   without the proxy) and the document is fetched as gzip for the rewrite. Only the answers the proxy rewrites need
   gzip/identity (document, iframe, /youtubei JSON). Everything the proxy relays untouched may keep the browser's own
   Accept-Encoding. If a "subresource" answer turns out to be html (error page) the existing br-skip path passes it
   through with its original Content-Encoding, so nothing is lost. */
class UpstreamAcceptEncodingTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    private val browser = "Accept-Encoding: gzip, deflate, br, zstd"
    private fun ae(line: String, dest: String?, extra: List<String> = emptyList()): String {
        val h = mutableListOf(browser, "Host: m.youtube.com") + extra
        return Http1.upstreamAcceptEncoding(line, if (dest == null) h else h + "Sec-Fetch-Dest: $dest")
    }
    private val ORIGIN_SAFE = "gzip, identity"
    private val BROWSER = "gzip, deflate, br, zstd"

    @Test fun scriptKeepsBrowserList() = assertEquals(BROWSER, ae("GET /s/player/x/player-plasma.js HTTP/1.1", "script"))
    @Test fun styleKeepsBrowserList() = assertEquals(BROWSER, ae("GET /s/player/x/mweb.css HTTP/1.1", "style"))
    @Test fun imageFontMediaKeepBrowserList() {
        for (d in listOf("image", "font", "audio", "video", "track"))
            assertEquals(d, BROWSER, ae("GET /a HTTP/1.1", d))
    }
    @Test fun documentStaysGzipOnly() = assertEquals(ORIGIN_SAFE, ae("GET /results?search_query=a HTTP/1.1", "document"))
    @Test fun iframeStaysGzipOnly() = assertEquals(ORIGIN_SAFE, ae("GET /embed/x HTTP/1.1", "iframe"))
    @Test fun youtubeiJsonStaysGzipOnlyEvenFromScript() {
        assertEquals(ORIGIN_SAFE, ae("POST /youtubei/v1/search?prettyPrint=false HTTP/1.1", "empty"))
        assertEquals(ORIGIN_SAFE, ae("POST /youtubei/v1/search?prettyPrint=false HTTP/1.1", "script"))
    }
    @Test fun unknownOrMissingDestStaysGzipOnly() {
        assertEquals(ORIGIN_SAFE, ae("GET /x HTTP/1.1", null))
        assertEquals(ORIGIN_SAFE, ae("GET /x HTTP/1.1", "somethingnew"))
    }
    @Test fun scriptWithoutBrowserAcceptEncodingFallsBackToGzip() {
        assertEquals(ORIGIN_SAFE, Http1.upstreamAcceptEncoding("GET /a.js HTTP/1.1", listOf("Sec-Fetch-Dest: script", "Host: x")))
    }
    @Test fun headerNameIsCaseInsensitive() {
        assertEquals(BROWSER, Http1.upstreamAcceptEncoding("GET /a.js HTTP/1.1", listOf("accept-encoding: gzip, deflate, br, zstd", "sec-fetch-dest: script")))
    }
}
