package com.ytfocus.app.proxy

import com.ytfocus.app.inject.HtmlProcessor
import org.junit.Assert.*
import org.junit.Test
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream

/**
 * lane/fuzz-ytf. A malformed request (bad Content-Length, too many or too large headers, broken chunk framing) must end in a
 * clean "400 + close" on the client side, never an exception into the connection handler, and never reach the origin
 * (the pool here has no route: any origin contact would fail the test with a 502). SYNTHETIC bytes. Written, NOT yet run.
 */
class RelayRejectTest {
    @get:org.junit.Rule val isolatedFilterState = IsolatedFilterState()
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    private val identity = HtmlProcessor { h, _, _ -> h }
    private val pool = OriginPool(protect = {}, route = { _, _ -> throw AssertionError("request must not reach the origin") })
    private class R(val keep: Boolean?, val text: String, val threw: Throwable?)
    private fun run(req: String): R {
        val out = ByteArrayOutputStream(); var keep: Boolean? = null; var err: Throwable? = null
        val th = Thread { try { keep = Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), out, "www.youtube.com", pool, identity) } catch (e: Throwable) { err = e } }
        th.start(); th.join(10_000); assertFalse("relay must end", th.isAlive)
        return R(keep, String(out.toByteArray(), Charsets.ISO_8859_1), err)
    }
    private fun assert400(what: String, req: String) {
        val r = run(req)
        assertNull("$what: no exception into the handler: ${r.threw}", r.threw)
        assertEquals("$what: connection closed", false, r.keep)
        assertTrue("$what: 400 answer, got '${r.text.take(40)}'", r.text.startsWith("HTTP/1.1 400"))
    }
    private val h = "POST /youtubei/v1/x HTTP/1.1\r\nHost: www.youtube.com\r\n"
    @Test fun badContentLengthGets400() {
        for (cl in listOf("abc", "5, 7", "-1", "1e3", "", "5,", ",5")) assert400("CL '$cl'", h + "Content-Length: $cl\r\n\r\nhello")
    }
    @Test fun conflictingContentLengthsGet400() = assert400("2 CL", h + "Content-Length: 5\r\nContent-Length: 7\r\n\r\nhello")
    @Test fun brokenChunkFramingGets400() {
        for (c in listOf("zz\r\nabc\r\n", "-1\r\n", "ffffffffffffffffff\r\n")) assert400("chunk '$c'", h + "Transfer-Encoding: chunked\r\n\r\n" + c)
    }
    @Test fun moreThan100HeadersGet400() {
        val many = (0 until 150).joinToString("") { "X-H$it: v\r\n" }
        assert400("150 headers", "GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\n" + many + "\r\n")
    }
    @Test fun headersOver64KbInTotalGet400() {
        val big = (0 until 20).joinToString("") { "X-B$it: " + "a".repeat(8000) + "\r\n" }
        assert400("160 KB of headers", "GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\n" + big + "\r\n")
    }
    @Test fun oneHeaderOver64KbGets400() = assert400("one 100 KB line", "GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\nX: " + "a".repeat(100_000) + "\r\n\r\n")
    @Test fun ordinaryBrowserSizedHeadersAreNotRefused() {
        val cookie = "Cookie: " + "k=v; ".repeat(1500) + "\r\n"   // ~7.5 KB
        val r = run("GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\n" + (0 until 40).joinToString("") { "X-H$it: v\r\n" } + cookie + "\r\n")
        assertFalse("must have been relayed (and failed at the fake origin), not 400", r.text.startsWith("HTTP/1.1 400"))
    }

    /* R3/R11 (critic 3). A peer that goes away or idles out is closed silently; a 400 written into a socket the browser is about to reuse breaks its next request. */
    private class TimeoutIn(val prefix: String) : java.io.InputStream() {
        private val src = prefix.toByteArray(Charsets.ISO_8859_1).inputStream()
        override fun read(): Int { val b = src.read(); if (b < 0) throw java.net.SocketTimeoutException("idle"); return b }
    }
    private fun runIdle(prefix: String): R {
        val out = ByteArrayOutputStream(); var keep: Boolean? = null; var err: Throwable? = null
        val th = Thread { try { keep = Http1.relay(BufferedInputStream(TimeoutIn(prefix)), out, "www.youtube.com", pool, identity) } catch (e: Throwable) { err = e } }
        th.start(); th.join(10_000); assertFalse(th.isAlive)
        return R(keep, String(out.toByteArray(), Charsets.ISO_8859_1), err)
    }
    private fun assertSilent(what: String, prefix: String) {
        val r = runIdle(prefix)
        assertEquals("$what: nothing written to the idle client, got '${r.text.take(40)}'", "", r.text)
        assertNull("$what: no exception: ${r.threw}", r.threw)
        assertEquals("$what: connection closed", false, r.keep)
    }
    @Test fun idleBeforeTheRequestLineIsClosedSilently() = assertSilent("idle keep-alive", "")
    @Test fun idleInTheMiddleOfTheRequestLineIsClosedSilently() = assertSilent("request line", "GET /fe")
    @Test fun idleInTheMiddleOfTheHeadIsClosedSilently() = assertSilent("head", "GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\nX: y")
    @Test fun idleInTheMiddleOfABodyIsClosedSilently() = assertSilent("body", h + "Content-Length: 10\r\n\r\nabc")
    @Test fun idleInTheMiddleOfAChunkIsClosedSilently() = assertSilent("chunk", h + "Transfer-Encoding: chunked\r\n\r\n5\r\nab")
    @Test fun repeatedIdenticalContentLengthIsAccepted() {
        val r = run(h + "Content-Length: 5, 5\r\n\r\nhello")
        assertFalse("a list of one repeated value is valid framing, got '${r.text.take(40)}'", r.text.startsWith("HTTP/1.1 400"))
    }
}
