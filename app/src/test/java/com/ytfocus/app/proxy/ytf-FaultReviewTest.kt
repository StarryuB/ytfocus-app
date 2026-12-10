package com.ytfocus.app.proxy

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.IOException
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.*
import kotlin.concurrent.thread

/* Cross-review findings on the fault-paths lane. */

class PlainRelayAuthTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @Test fun proxyCredentialsNeverReachThePlainOrigin() {
        val origin = ServerSocket(0); var seen = ""
        val t = thread(isDaemon = true) {
            val c = origin.accept(); val b = ByteArray(2048); val n = c.getInputStream().read(b); seen = String(b, 0, maxOf(n, 0))
            c.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nhi".toByteArray()); c.close()
        }
        val front = ServerSocket(0)
        val browser = Socket("127.0.0.1", front.localPort); val client = front.accept()
        val head = "GET / HTTP/1.1\r\nHost: 127.0.0.1:${origin.localPort}\r\nProxy-Authorization: Basic c2VjcmV0\r\nX-YTF-Auth: tok-123\r\nProxy-Connection: keep-alive\r\nAccept: */*\r\n\r\n"
        relayPlainOnce(client, head, { h, p -> Socket(h, p) }, 2000)
        client.close(); t.join(2000)
        browser.getInputStream().readBytes()
        assertFalse(seen, seen.contains("Proxy-Authorization", true))
        assertFalse(seen, seen.contains("X-YTF-Auth", true))
        assertFalse(seen, seen.contains("tok-123"))
        assertTrue(seen, seen.contains("Host: 127.0.0.1"))
        assertTrue(seen, seen.contains("Accept: */*"))
    }
}

class MitmRejectTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val dir = java.nio.file.Files.createTempDirectory("ytf-rej").toFile()
    private val certs = Certs(generateCa(dir, File(dir, "k"), File(dir, "c")))
    private val srv = ServerSocket(0)
    @After fun down() { srv.close() }

    private fun serverResult(clientSide: (Socket) -> Unit): Throwable? {
        var err: Throwable? = null
        val t = thread(isDaemon = true) {
            val c = srv.accept()
            try {
                val ssl = certs.serverContext("www.youtube.com").socketFactory.createSocket(c, "www.youtube.com", 443, false) as SSLSocket
                ssl.useClientMode = false; ssl.soTimeout = 3000
                handshakeOrThrow(ssl)
            } catch (e: Throwable) { err = e } finally { c.close() }
        }
        val cl = Socket("127.0.0.1", srv.localPort)
        try { clientSide(cl) } finally { cl.close() }
        t.join(5000)
        return err
    }

    @Test fun browserThatDoesNotTrustTheCaCountsAsRejection() {
        val e = serverResult { s ->
            val ctx = SSLContext.getInstance("TLS").apply { init(null, null, null) } /* default trust: our CA is not in it */
            try { (ctx.socketFactory.createSocket(s, "www.youtube.com", 443, false) as SSLSocket).startHandshake() } catch (_: Exception) {}
        }
        assertTrue("got $e", e is MitmHandshakeFailed)
    }

    @Test fun socketClosedMidHandshakeIsNotARejection() {
        val e = serverResult { s -> s.getOutputStream().write(byteArrayOf(0x16, 0x03, 0x01, 0x00, 0x30, 0x01)); s.getOutputStream().flush() }
        assertNotNull(e)
        assertFalse("a dropped connection must not count towards pausing the filter: $e", e is MitmHandshakeFailed)
    }

    @Test fun onlyCertificateAlertsCount() {
        assertTrue(isCertRejection(javax.net.ssl.SSLHandshakeException("Received fatal alert: certificate_unknown")))
        assertTrue(isCertRejection(javax.net.ssl.SSLHandshakeException("Received fatal alert: unknown_ca")))
        assertTrue(isCertRejection(javax.net.ssl.SSLHandshakeException("Received fatal alert: bad_certificate")))
        assertTrue(isCertRejection(javax.net.ssl.SSLException("wrapped", javax.net.ssl.SSLHandshakeException("error:SSLV3_ALERT_CERTIFICATE_UNKNOWN"))))
        assertFalse(isCertRejection(javax.net.ssl.SSLHandshakeException("Remote host terminated the handshake")))
        assertFalse(isCertRejection(javax.net.ssl.SSLException("Read timed out")))
        assertFalse(isCertRejection(javax.net.ssl.SSLHandshakeException("Received fatal alert: handshake_failure")))
    }
}

class CaTrustStateTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @After fun reset() { CaTrustState.policy = null }

    @Test fun pausedEndsWhenTheTunnelWindowEnds() {
        val p = MitmFailPolicy(threshold = 1, windowMs = 60_000, tunnelMs = 300_000)
        CaTrustState.policy = p
        p.recordHandshakeFailure("www.youtube.com", 1_000)
        assertTrue(CaTrustState.isPaused(2_000))
        assertTrue(CaTrustState.isPaused(299_000))
        assertFalse("no handshake is needed to clear it", CaTrustState.isPaused(301_001))
    }
    @Test fun notPausedWithoutPolicy() { CaTrustState.policy = null; assertFalse(CaTrustState.isPaused(0)) }
}

class CaReadErrorTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun unreadableKeyIsNotDeleted() {
        val d = java.nio.file.Files.createTempDirectory("ytf-rd").toFile()
        generateCa(d, File(d, "key.der"), File(d, "cert.der"))
        val key = File(d, "key.der"); key.delete(); key.mkdirs(); File(key, "x").writeText("x") /* reading it throws IOException: a temporary read error, not a damaged file */
        val certBefore = File(d, "cert.der").readBytes()
        try { loadOrGenerateCa(d); fail("a read error must not silently make a new CA") } catch (_: IOException) {}
        assertTrue(key.isDirectory)
        assertArrayEquals(certBefore, File(d, "cert.der").readBytes())
    }
}

class GuardedTunnelTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun pair(): Pair<Socket, Socket> { val f = ServerSocket(0); val b = Socket("127.0.0.1", f.localPort); val c = f.accept(); f.close(); return b to c }

    @Test fun refusedTunnelClosesTheClient() {
        val (browser, client) = pair(); browser.soTimeout = 2000
        val ran = AtomicInteger()
        assertFalse(guardedTunnel(TunnelLimiter(0), client) { ran.incrementAndGet() })
        assertEquals(0, ran.get())
        assertTrue("client socket must be closed", client.isClosed)
        assertEquals(-1, browser.getInputStream().read())
    }
    @Test fun acceptedTunnelRunsAndReleasesTheSlot() {
        val (_, client) = pair(); val l = TunnelLimiter(1)
        assertTrue(guardedTunnel(l, client) { assertEquals(1, l.active) })
        assertEquals(0, l.active)
    }
    @Test fun slotIsReleasedWhenTheTunnelThrows() {
        val (_, client) = pair(); val l = TunnelLimiter(1)
        try { guardedTunnel(l, client) { throw IOException("boom") } } catch (_: IOException) {}
        assertEquals(0, l.active)
    }
}
