package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test

/** lane/fuzz-ytf. Plain-HTTP fallback: the head is read as ISO-8859-1 and must leave as ISO-8859-1 (was default UTF-8: bytes above 127 doubled). SYNTHETIC. Written, NOT yet run. */
class PlainRequestBytesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val utf8 = "Tiếng Việt".toByteArray(Charsets.UTF_8)
    private val asChars = String(utf8, Charsets.ISO_8859_1)   // what the head reader hands over
    @Test fun rawBytesAboveAsciiLeaveUnchanged() {
        val b = plainRequestBytes("GET /a%20b HTTP/1.1", listOf("Host: example.com", "Cookie: n=$asChars"))
        val i = b.toList().windowed(utf8.size).indexOfFirst { it == utf8.toList() }
        assertTrue("cookie bytes must be the original bytes, not double-encoded", i >= 0)
        assertFalse("no 0xC3 0x83 style doubling", String(b, Charsets.ISO_8859_1).contains("Ã\u0083"))
    }
    @Test fun requestLineWithRawBytesLeavesUnchanged() {
        val b = plainRequestBytes("GET /$asChars HTTP/1.1", listOf("Host: example.com"))
        assertTrue(b.toList().windowed(utf8.size).any { it == utf8.toList() })
    }
    @Test fun tokenAndCredentialsAreStillDroppedAndHeadIsClosed() {
        val s = String(plainRequestBytes("GET / HTTP/1.1", listOf("Host: h", "X-YTF-Auth: t", "Proxy-Authorization: x", "Connection: keep-alive", "A: b")), Charsets.ISO_8859_1)
        assertEquals("GET / HTTP/1.1\r\nHost: h\r\nA: b\r\nConnection: close\r\n\r\n", s)
    }

    /* rc-1.39 relayPlainOnce stopped using plainForwardHeaders: the proxy token went to the plain-HTTP origin again. End to end on loopback. */
    @Test fun relayPlainOnceKeepsTheProxyTokenAndCredentialsAndRawBytes() {
        val origin = java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))
        val sink = java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))
        var got = ByteArray(0)
        val t = Thread { origin.accept().use { c -> val b = java.io.ByteArrayOutputStream(); var x = 0
            while (true) { val r = c.getInputStream().read(); if (r < 0) break; b.write(r); x = (x shl 8) or r; if (x == 0x0D0A0D0A) break }
            got = b.toByteArray(); c.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\n\r\n".toByteArray()) } }.apply { isDaemon = true; start() }
        try {
            val client = java.net.Socket("127.0.0.1", sink.localPort)
            val head = "GET / HTTP/1.1\r\nHost: 127.0.0.1:${origin.localPort}\r\nX-YTF-Auth: secrettoken\r\nProxy-Authorization: Basic eDp5\r\nCookie: n=$asChars\r\nConnection: keep-alive\r\n\r\n"
            relayPlainOnce(client, head, { h, p -> java.net.Socket(h, p) }, 5000)
            t.join(5000)
            val s = String(got, Charsets.ISO_8859_1)
            assertFalse("proxy token reached the origin", s.contains("secrettoken") || s.contains("X-YTF-Auth", true))
            assertFalse("Proxy-Authorization reached the origin", s.contains("Proxy-Authorization", true))
            assertTrue("cookie bytes unchanged", got.toList().windowed(utf8.size).any { it == utf8.toList() })
            client.close()
        } finally { origin.close(); sink.close() }
    }
}
