package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

/**
 * lane/http1-rewrite-edges. Edges of an HTTP/1.x answer through the MITM that the fuzz files do not pin:
 * an EMPTY LINE before the status line (RFC 9112 5.2 robustness: a recipient ignores at least one; Chrome and Firefox
 * render such a page, the relay answers 502 = the page breaks only through the proxy), a blank-line flood (must end,
 * one complete answer), duplicate Content-Encoding lines (header() takes the first: an unknown first coding sends the
 * body through byte for byte), an unsupported Transfer-Coding list (a clean loud 502, never a half answer), an empty
 * HTML body (delivered, not an error). What passes through MUST stay whole: a rewrite or framing hiccup never breaks
 * the page. Loopback TLS origin (FakeTlsOrigin), SYNTHETIC bytes. Written, NOT compiled, NOT run (coordinator builds).
 */
class HttpRespRewriteEdgeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:org.junit.Rule val isolated = IsolatedFilterState()
    @get:org.junit.Rule val proxyState = ProxyStateRule()

    private val L = Charsets.ISO_8859_1
    private fun text(b: ByteArray) = String(b, L)
    private fun statusOf(out: ByteArray) = text(out).substringBefore("\r\n")
    private fun headOf(out: ByteArray) = text(out).substringBefore("\r\n\r\n")
    private fun get(path: String = "/x") = "GET $path HTTP/1.1\r\nHost: www.youtube.com\r\nAccept-Encoding: gzip\r\n\r\n"
    private fun gz(b: ByteArray) = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(b) } }.toByteArray()
    private fun raw(s: javax.net.ssl.SSLSocket, wire: String) {
        s.outputStream.write(wire.toByteArray(L)); s.outputStream.flush()
    }
    private fun page(marker: String) = "<html><head><title>t</title></head><body>$marker</body></html>".toByteArray(L)
    private fun htmlResp(body: ByteArray, ctype: String = "text/html") =
        "HTTP/1.1 200 OK\r\nContent-Type: $ctype\r\nContent-Length: ${body.size}\r\n\r\n" + text(body)

    /** [RED] one CRLF before the status line: RFC 9112 5.2 says ignore at least one empty line; both big browsers do.
     *  The relay reads it as the status line, fails "origin sent a bad status line" and answers 502 (Http1.kt: readAsciiLine
     *  at the response head returns "" and the HTTP/1. check throws). Expected: the page, whole. */
    @Test fun aSingleEmptyLineBeforeTheStatusLineIsIgnored() {
        val body = page("LEAD1")
        FakeTlsOrigin { s, _, _ -> raw(s, "\r\n" + htmlResp(body)) }.use { o ->
            val out = o.relay(get())
            assertEquals("HTTP/1.1 200 OK", statusOf(out))
            assertEquals(text(body), text(clientBody(out)))
        }
    }

    /** [RED] two empty lines (a keep-alive stray CRLF plus a buggy origin): still inside the robustness cap, delivered whole. */
    @Test fun twoEmptyLinesBeforeTheStatusLineAreIgnored() {
        val body = page("LEAD2")
        FakeTlsOrigin { s, _, _ -> raw(s, "\r\n\r\n" + htmlResp(body)) }.use { o ->
            val out = o.relay(get())
            assertEquals("HTTP/1.1 200 OK", statusOf(out))
            assertEquals(text(body), text(clientBody(out)))
        }
    }

    /** [guard] a blank-line FLOOD must not hold the relay: it ends with exactly one complete answer (the page or a clean 502). */
    @Test fun aBlankLineFloodEndsWithOneCompleteAnswer() {
        val body = page("FLOOD")
        FakeTlsOrigin { s, _, _ -> raw(s, "\r\n".repeat(100) + htmlResp(body)) }.use { o ->
            val out = o.relay(get())
            val st = statusOf(out)
            assertTrue("page or clean 502, got: $st", st == "HTTP/1.1 200 OK" || st.startsWith("HTTP/1.1 502"))
            val head = headOf(out)
            assertTrue("exactly one status line in the head", head.lines().none { it.startsWith("HTTP/1.1 ", true) && it != st })
        }
    }

    /** [guard] duplicate Content-Encoding lines: header() reads the FIRST; an unknown first coding ("br") means the body
     *  cannot be decoded for a rewrite, so it passes through byte for byte with BOTH original headers (Http1.kt header(),
     *  decodeForRewrite returns null for br). Never a half-decoded page. */
    @Test fun duplicateContentEncodingLinesGoThroughUntouched() {
        val body = gz(page("DUPCE"))
        FakeTlsOrigin { s, _, _ ->
            raw(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Encoding: br\r\nContent-Encoding: gzip\r\nContent-Length: ${body.size}\r\n\r\n" + text(body))
        }.use { o ->
            val out = o.relay(get())
            assertEquals("HTTP/1.1 200 OK", statusOf(out))
            assertArrayEquals(body, clientBody(out))
            val encs = headOf(out).lines().filter { it.startsWith("Content-Encoding:", true) }
            assertEquals(listOf("Content-Encoding: br", "Content-Encoding: gzip"), encs)
        }
    }

    /** [DECISION, guard] a Transfer-Coding list the relay does not understand ("gzip, chunked": RFC 9112 6.3 would read it
     *  chunked, but the coding before it stays applied with no Content-Encoding to name it) is refused with a clean 502,
     *  never passed half-framed (Http1.kt responseFraming throws "unsupported Transfer-Encoding"). An alternative would be
     *  streaming the raw bytes to close; the loud refusal is the design. */
    @Test fun anUnsupportedTransferCodingListIsAClean502() {
        FakeTlsOrigin { s, _, _ ->
            raw(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nTransfer-Encoding: gzip, chunked\r\n\r\n5\r\nhello\r\n0\r\n\r\n")
        }.use { o ->
            val out = o.relay(get())
            assertTrue("clean 502, got: ${statusOf(out)}", statusOf(out).startsWith("HTTP/1.1 502"))
        }
    }

    /** [guard] an empty HTML body (Content-Length: 0) is delivered as itself, not an error (the rewrite gates on a non-empty body). */
    @Test fun anEmptyHtmlBodyIsDeliveredWhole() {
        FakeTlsOrigin { s, _, _ -> raw(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: 0\r\n\r\n") }.use { o ->
            val out = o.relay(get())
            assertEquals("HTTP/1.1 200 OK", statusOf(out))
            assertEquals(0, clientBody(out).size)
        }
    }
}
