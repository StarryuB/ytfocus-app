package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

/**
 * Redirect answers through the MITM relay. The relay never follows a Location: a 3xx is an ordinary answer whose
 * headers pass verbatim (minus the hop-by-hop set), the body is framed and possibly rewritten like any other, and the
 * NEXT request the browser makes is routed by its own SNI (MITM for a filtered name, blind tunnel otherwise). So a
 * redirect to or from a filtered host, a redirect loop, a 303 method change or a 307/308 body are the browser's
 * semantics; what the relay owes is: Location never parsed (garbage cannot crash it or leak a host), a line with
 * control bytes dropped (Http1.kt:63 hasControl), duplicates kept verbatim, and the body whole. Guards, expected
 * PASS (behavior read from Http1.kt). Loopback TLS origin, SYNTHETIC bytes. Written, NOT compiled, NOT run.
 */
class Redirect3xxEdgeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:org.junit.Rule val isolated = IsolatedFilterState()
    @get:org.junit.Rule val proxyState = ProxyStateRule()

    private val L = Charsets.ISO_8859_1
    private fun text(b: ByteArray) = String(b, L)
    private fun statusOf(out: ByteArray) = text(out).substringBefore("\r\n")
    private fun headLines(out: ByteArray) = text(out).substringBefore("\r\n\r\n").lines()
    private fun locations(out: ByteArray) = headLines(out).filter { it.startsWith("Location:", true) }
    private fun get(path: String = "/x") = "GET $path HTTP/1.1\r\nHost: www.youtube.com\r\nAccept-Encoding: gzip\r\n\r\n"
    private fun gz(b: ByteArray) = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(b) } }.toByteArray()
    private fun raw(s: javax.net.ssl.SSLSocket, status: String, headers: List<String>, body: ByteArray = ByteArray(0)) {
        s.outputStream.write((status + "\r\n" + headers.joinToString("") { "$it\r\n" } + "\r\n").toByteArray(L))
        s.outputStream.write(body); s.outputStream.flush()
    }

    /** [guard] absolute, relative, empty and DUPLICATE Location lines all pass verbatim and in order; the relay never reads them. */
    @Test fun locationLinesPassVerbatimAbsoluteRelativeEmptyAndDuplicate() {
        FakeTlsOrigin { s, _, _ ->
            raw(s, "HTTP/1.1 302 Found", listOf(
                "Content-Type: text/plain",
                "Location: https://www.evil-but-not-filtered.example/x?a=1&b=2",
                "Location: /relative/next",
                "Location:",
                "Content-Length: 0"))
        }.use { o ->
            val out = o.relay(get())
            assertEquals("HTTP/1.1 302 Found", statusOf(out))
            assertEquals(listOf(
                "Location: https://www.evil-but-not-filtered.example/x?a=1&b=2",
                "Location: /relative/next",
                "Location:"), locations(out))
        }
    }

    /** [guard] a Location line carrying control bytes is DROPPED (Http1.kt:63: a line the browser may reject the whole
     *  answer for): the rest of the answer stays well-formed, no crash, the dropped line takes no host anywhere. */
    @Test fun aLocationLineWithControlBytesIsDroppedAndTheAnswerStaysWhole() {
        FakeTlsOrigin { s, _, _ ->
            raw(s, "HTTP/1.1 302 Found", listOf(
                "Content-Type: text/plain",
                "Location: https://a.example/\u0007inject",
                "X-Keep: yes",
                "Content-Length: 2"), "ok".toByteArray(L))
        }.use { o ->
            val out = o.relay(get())
            assertEquals("HTTP/1.1 302 Found", statusOf(out))
            assertTrue("no Location survives", locations(out).isEmpty())
            assertTrue(headLines(out).any { it == "X-Keep: yes" })
            assertEquals("ok", text(clientBody(out)))
        }
    }

    /** [guard] a 301 with a gzip text/html body is a rewrite candidate like any page: the browser gets a decodable
     *  identity body (rewritten or not) with fresh framing, and Location untouched. An HTML answer is streamed
     *  head-first (streamHtml) and framed chunked, so no Content-Length is owed; the guard is that the origin's
     *  gzipped length never survives next to the decoded body. */
    @Test fun aGzipHtml301IsDecodedReframedAndKeepsItsLocation() {
        val page = "<html><head><title>moved</title></head><body>gone</body></html>".toByteArray(L)
        FakeTlsOrigin { s, _, _ ->
            raw(s, "HTTP/1.1 301 Moved Permanently", listOf(
                "Content-Type: text/html",
                "Content-Encoding: gzip",
                "Location: https://www.youtube.com/there",
                "Content-Length: ${gz(page).size}"), gz(page))
        }.use { o ->
            val out = o.relay(get())
            assertEquals("HTTP/1.1 301 Moved Permanently", statusOf(out))
            assertEquals(listOf("Location: https://www.youtube.com/there"), locations(out))
            val body = clientBody(out)
            assertEquals(text(page), text(body))
            headLines(out).firstOrNull { it.startsWith("Content-Length:", true) }
                ?.let { assertEquals("a surviving Content-Length must match the decoded body", body.size.toString(), it.substringAfter(':').trim()) }
        }
    }

    /** [guard] a 307 with a chunked body: the body is de-chunked and re-framed whole; the browser may resend the
     *  upload to the next hop, but that next request is its own exchange. */
    @Test fun aChunked307KeepsItsBodyWhole() {
        val body = "redirect-body-".repeat(50).toByteArray(L)
        FakeTlsOrigin { s, _, _ ->
            val chunked = "5\r\n${text(body).take(5)}\r\n" + Integer.toHexString(body.size - 5) + "\r\n" + text(body).drop(5) + "\r\n0\r\n\r\n"
            raw(s, "HTTP/1.1 307 Temporary Redirect", listOf(
                "Content-Type: text/plain",
                "Location: /elsewhere",
                "Transfer-Encoding: chunked"), chunked.toByteArray(L))
        }.use { o ->
            val out = o.relay(get())
            assertEquals("HTTP/1.1 307 Temporary Redirect", statusOf(out))
            assertEquals(text(body), text(clientBody(out)))
        }
    }
}
