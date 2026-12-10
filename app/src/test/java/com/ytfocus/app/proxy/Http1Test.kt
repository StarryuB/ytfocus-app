package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.BufferedInputStream

class Http1Test {
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    private fun inp(s: String) = BufferedInputStream(s.toByteArray(Charsets.ISO_8859_1).inputStream())

    @Test fun contentLengthBody() {
        val i = inp("hello" + "GET /next HTTP/1.1\r\n")
        assertEquals("hello", String(Http1.readRequestBody(listOf("Content-Length: 5"), i)))
        // the next request line must still be intact (no desync)
        assertEquals('G'.code, i.read())
    }

    @Test fun chunkedRequestBodyIsDechunkedWithoutDesync() {
        val i = inp("5\r\nhello\r\n6;ext=1\r\n world\r\n0\r\nX-T: 1\r\n\r\n" + "GET /next HTTP/1.1\r\n")
        val body = Http1.readRequestBody(listOf("Transfer-Encoding: chunked"), i)
        assertEquals("hello world", String(body))
        assertEquals('G'.code, i.read())
    }

    @Test fun noBodyHeaders() {
        val i = inp("GET /x")
        assertEquals(0, Http1.readRequestBody(emptyList(), i).size)
        assertEquals('G'.code, i.read())
    }

    @Test fun truncatedBodyThrows() {
        try {
            Http1.readRequestBody(listOf("Content-Length: 10"), inp("abc"))
            fail("expected EOF")
        } catch (e: java.io.EOFException) { }
    }

    @Test fun altSvcIsReplacedByClear() {
        val out = Http1.clientResponseHeaders(listOf("Content-Type: text/html", "Alt-Svc: h3=\":443\"; ma=2592000", "alt-svc: clear", "Content-Length: 5"))
        assertEquals(listOf("Content-Type: text/html", "Alt-Svc: clear"), out)
    }
}
