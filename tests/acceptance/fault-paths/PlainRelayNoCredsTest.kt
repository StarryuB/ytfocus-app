package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.net.ServerSocket
import java.net.Socket

/**
 * ACCEPTANCE test for lane/fault-paths (critic review by lane/fuzz-ytf). NOT in the fuzz-ytf source set: it calls relayPlainOnce,
 * which only exists on lane/fault-paths. Copy to app/src/test/java/com/ytfocus/app/proxy/ there.
 * relayPlainOnce replaced plainOnce but dropped plainForwardHeaders: the proxy token (X-YTF-Auth) and Proxy-Authorization
 * went to the plain-HTTP origin. SYNTHETIC. Written, NOT run.
 */
class PlainRelayNoCredsTest {
    @Test fun proxyTokenAndProxyAuthorizationNeverReachThePlainOrigin() {
        val origin = ServerSocket(0); val seen = java.util.concurrent.atomic.AtomicReference("")
        val t = Thread { origin.accept().use { s ->
            val b = StringBuilder(); val i = s.getInputStream()
            while (!b.endsWith("\r\n\r\n")) { val c = i.read(); if (c < 0) break; b.append(c.toChar()) }
            seen.set(b.toString()); s.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\n\r\n".toByteArray())
        } }; t.start()
        val lsn = ServerSocket(0)
        val c = Socket("127.0.0.1", lsn.localPort); val server = lsn.accept()
        val head = "GET / HTTP/1.1\r\nHost: 127.0.0.1:${origin.localPort}\r\nX-YTF-Auth: 0123abcd\r\nProxy-Authorization: Basic eDp5\r\nProxy-Connection: keep-alive\r\nAccept: */*\r\n\r\n"
        relayPlainOnce(server, head, { h, p -> Socket(h, p) })
        t.join(5000); c.close(); server.close(); lsn.close(); origin.close()
        val got = seen.get().lowercase()
        assertTrue("origin saw the request", got.startsWith("get / http/1.1"))
        assertFalse("proxy token leaked: $got", got.contains("x-ytf-auth"))
        assertFalse("proxy credentials leaked: $got", got.contains("proxy-authorization"))
        assertTrue("normal headers still pass", got.contains("accept: */*"))
    }
}
