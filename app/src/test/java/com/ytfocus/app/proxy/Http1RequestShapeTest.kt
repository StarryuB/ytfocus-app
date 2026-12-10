package com.ytfocus.app.proxy

import com.ytfocus.app.inject.HtmlProcessor
import org.junit.Assert.*
import org.junit.Test
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.SocketTimeoutException
import java.util.Random
import javax.net.ssl.HandshakeCompletedListener
import javax.net.ssl.SSLSession
import javax.net.ssl.SSLSocket

/** Request shapes a browser never sends must be answered 400 and never reach the origin (desync vectors: a header the origin may read as framing
 *  but the relay did not). SYNTHETIC requests; written RED-first, NOT compiled, NOT run. */
class Http1RequestShapeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private class FakeSsl(private val data: ByteArray, private val stall: Boolean, seed: Long) : SSLSocket() {
        val sent = ByteArrayOutputStream()
        @Volatile private var closed = false
        private val rnd = Random(seed)
        private val ins = object : InputStream() {
            var p = 0
            private fun end(): Int = if (stall) throw SocketTimeoutException("fake stall") else -1
            override fun read(): Int = if (p < data.size) data[p++].toInt() and 0xFF else end()
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (len == 0) return 0
                if (p >= data.size) return end()
                val n = minOf(len, data.size - p, 1 + rnd.nextInt(4096))
                System.arraycopy(data, p, b, off, n); p += n; return n
            }
        }
        override fun getInputStream(): InputStream = ins
        override fun getOutputStream(): OutputStream = sent
        override fun close() { closed = true }
        override fun isClosed(): Boolean = closed
        override fun isInputShutdown(): Boolean = false
        override fun isOutputShutdown(): Boolean = false
        override fun setSoTimeout(timeout: Int) {}
        override fun getSoTimeout(): Int = 0
        override fun getSupportedCipherSuites(): Array<String> = arrayOf()
        override fun getEnabledCipherSuites(): Array<String> = arrayOf()
        override fun setEnabledCipherSuites(suites: Array<String>?) {}
        override fun getSupportedProtocols(): Array<String> = arrayOf()
        override fun getEnabledProtocols(): Array<String> = arrayOf()
        override fun setEnabledProtocols(protocols: Array<String>?) {}
        override fun getSession(): SSLSession = throw UnsupportedOperationException()
        override fun addHandshakeCompletedListener(listener: HandshakeCompletedListener?) {}
        override fun removeHandshakeCompletedListener(listener: HandshakeCompletedListener?) {}
        override fun startHandshake() {}
        override fun setUseClientMode(mode: Boolean) {}
        override fun getUseClientMode(): Boolean = true
        override fun setNeedClientAuth(need: Boolean) {}
        override fun getNeedClientAuth(): Boolean = false
        override fun setWantClientAuth(want: Boolean) {}
        override fun getWantClientAuth(): Boolean = false
        override fun setEnableSessionCreation(flag: Boolean) {}
        override fun getEnableSessionCreation(): Boolean = true
    }

    private class FakePool(private val make: () -> FakeSsl) : OriginPool(protect = { }) {
        override fun connect(host: String, port: Int): SSLSocket = make()
    }

    private val OK = "HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nok".toByteArray()
    private class Res(val toClient: String, val toOrigin: String, val keep: Boolean)
    private fun run(req: String): Res {
        var fake: FakeSsl? = null
        val pool = object : OriginPool(protect = { }) { override fun connect(host: String, port: Int): SSLSocket = FakeSsl(OK, false, 1L).also { fake = it } }
        val out = ByteArrayOutputStream()
        val keep = Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), out, "www.youtube.com", pool, HtmlProcessor { h, _, _ -> h })
        return Res(String(out.toByteArray(), Charsets.ISO_8859_1), String(fake?.sent?.toByteArray() ?: ByteArray(0), Charsets.ISO_8859_1), keep)
    }
    private fun refused(what: String, req: String) {
        val r = run(req)
        assertTrue("$what: expected 400, got: " + r.toClient.take(60), r.toClient.startsWith("HTTP/1.1 400"))
        assertEquals("$what: nothing may reach the origin", "", r.toOrigin)
        assertFalse("$what: connection must close", r.keep)
    }
    private fun get(vararg hdr: String, line: String = "GET /watch HTTP/1.1") = line + "\r\nHost: www.youtube.com\r\n" + hdr.joinToString("") { it + "\r\n" } + "\r\n"

    @Test fun spaceBeforeColonInFramingNameIsRefused() {
        refused("CL space", "POST /x HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length : 5\r\n\r\nhello")
        refused("TE space", "POST /x HTTP/1.1\r\nHost: www.youtube.com\r\nTransfer-Encoding : chunked\r\n\r\n0\r\n\r\n")
        refused("tab before colon", get("Content-Length\t: 5"))
    }
    @Test fun headerLineWithoutColonIsRefused() { refused("no colon", get("garbage line without colon")); refused("empty name", get(": novalue")) }
    @Test fun nonTokenHeaderNamesAreRefused() {
        refused("space in name", get("Content Length: 5")); refused("NUL in name", get("X\u0000Y: v")); refused("slash", get("X/Y: v")); refused("8-bit name", get("X\u00e9: v"))
    }
    @Test fun foldedFirstHeaderLineIsRefused() { refused("fold as first header", "GET /x HTTP/1.1\r\n folded: v\r\nHost: www.youtube.com\r\n\r\n") }
    @Test fun targetWithBytesOutside21To7eIsRefused() {
        for ((n, t) in listOf("NUL" to "/x\u0000y", "control" to "/x\u0001", "DEL" to "/x\u007f", "8-bit" to "/\u00e9", "tab" to "/x\ty")) refused("target $n", "GET $t HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n")
    }
    @Test fun ordinaryRequestWithUnusualButValidHeaderNamesPasses() {
        val r = run(get("X-Client-Data: CIa2yQEIpbbJAQ==", "sec-ch-ua-platform: \"Android\"", "X_under.score~ok: 1", line = "GET /watch?v=abc%20d&x=1 HTTP/1.1"))
        assertTrue("got: " + r.toClient.take(60), r.toClient.startsWith("HTTP/1.1 200"))
        assertTrue(r.toOrigin.startsWith("GET /watch?v=abc%20d&x=1 HTTP/1.1\r\n"))
        assertTrue(r.toOrigin.contains("X-Client-Data: CIa2yQEIpbbJAQ==\r\n")); assertTrue(r.toOrigin.contains("X_under.score~ok: 1\r\n"))
    }
    @Test fun validFoldedValueAndPostBodyStillPass() {
        val r = run("POST /youtubei/v1/next HTTP/1.1\r\nHost: www.youtube.com\r\nX-A: one\r\n two\r\nContent-Length: 5\r\n\r\nhello")
        assertTrue(r.toClient.startsWith("HTTP/1.1 200")); assertTrue(r.toOrigin.contains("X-A: one two\r\n")); assertTrue(r.toOrigin.endsWith("\r\n\r\nhello"))
    }

    /* ---------- audit additions (guards, expected PASS) ---------- */

    /** [guard] a space inside the request target breaks the REQUEST_LINE full match: 400, nothing upstream.
     *  Without it the relay would forward a line the origin parses differently (desync by tokenization). */
    @Test fun aSpaceInTheRequestTargetIsRefused() {
        refused("space in target", "GET /a b HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n")
        refused("extra token", "GET /watch HTTP/1.1 extra\r\nHost: www.youtube.com\r\n\r\n")
    }

    /** [guard] duplicate Host lines are forwarded verbatim and in order (routing is by the CONNECT authority in the
     *  MITM, never by this header); the framing of the request is untouched. The origin decides which Host it likes. */
    @Test fun duplicateHostLinesPassVerbatim() {
        val r = run("GET /watch HTTP/1.1\r\nHost: www.youtube.com\r\nHost: m.youtube.com\r\nX-Mark: 1\r\n\r\n")
        assertTrue("got: " + r.toClient.take(60), r.toClient.startsWith("HTTP/1.1 200"))
        val heads = r.toOrigin.substringBefore("\r\n\r\n").lines()
        assertEquals(listOf("Host: www.youtube.com", "Host: m.youtube.com"), heads.filter { it.startsWith("Host:", true) })
        assertTrue(heads.any { it == "X-Mark: 1" })
    }

    /** [guard] a control byte in a header VALUE is never a line break: the line is forwarded as one line, verbatim,
     *  so it cannot split into a smuggled header or request (names are the strict side, refused elsewhere). */
    @Test fun aControlByteInAHeaderValueStaysOnItsOwnLine() {
        val r = run("GET /watch HTTP/1.1\r\nHost: www.youtube.com\r\nX-A: one\u0007two\r\n\r\n")
        assertTrue("got: " + r.toClient.take(60), r.toClient.startsWith("HTTP/1.1 200"))
        assertTrue(r.toOrigin.contains("X-A: one\u0007two\r\n"))
        assertEquals("no extra line appeared", 0, r.toOrigin.substringBefore("\r\n\r\n").lines().count { it.startsWith("two") })
    }
}
