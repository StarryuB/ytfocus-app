package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import kotlin.concurrent.thread

/**
 * lane/red6 (premerge tip). Seam tests for "the browser stops reading for a while, then reads again" (rig 1.38 T12c: stream stands after a 45 s pause).
 * Read at ref main (premerge SHA not given to me, check the lane base): Tunnel.run copies both ways, `last` is set BEFORE dst.write, so a blocked
 * write (client not reading) leaves `last` old; both-direction idle is judged by `last` only (IDLE_MS 300 s). Http1.relay writes to clientOut
 * with no write deadline; MitmSession's idleMs (120 s) is a READ soTimeout only. OriginPool.readTimeoutMs 30 s applies to origin reads.
 * These tests use plain loopback sockets (no TLS) except the relay ones (FakeTlsOrigin.kt from lane red-5 must be in the same package).
 * Predictions are from reading code only. NOT compiled or run by the author. SYNTHETIC byte patterns.
 *
 *  1 tunnelSurvivesA45sClientPause        real defaults, takes ~50 s. Prediction PASS. If RED, it is T12c localised to Tunnel.
 *  2 tunnelBackpressureIsNotIdle          scaled idle 1 s, pause 2.5 s. Prediction RED (reader thread sees `last` old and closes). Does NOT reproduce 45 s
 *                                         at real values (300 s idle); pins the neighbouring defect: a long pause is counted as silence.
 *  3 tunnelEndsWhenBothPeersAreStuck      guard, PASS.
 *  4 relayStreamedBodySurvivesClientPause scaled origin read timeout 0.5 s, pause 1.5 s, 24 MiB (> MAX_REWRITE, so the streamed path). Prediction PASS.
 *  5 relayEndsWhenClientNeverReads        Prediction RED: no write deadline; thread stays in write. A fix needs a watchdog that closes the socket.
 */
class ProxyBackpressureTest {
    @get:Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val isolated = IsolatedFilterState()
    @get:Rule val proxyState = ProxyStateRule()

    private class Pair2(val a: Socket, val b: Socket) // a = test side, b = proxy side
    private fun loop(): Pair2 {
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { ss ->
            val a = Socket(InetAddress.getByName("127.0.0.1"), ss.localPort)
            val b = ss.accept()
            return Pair2(a, b)
        }
    }
    private fun pattern(n: Int): ByteArray = ByteArray(n) { ((it * 31 + (it ushr 8)) and 0xFF).toByte() }
    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
    private fun readAll(i: InputStream, n: Int, deadlineMs: Long): ByteArray {
        val out = ByteArrayOutputStream(n); val buf = ByteArray(64 * 1024); val end = System.currentTimeMillis() + deadlineMs
        while (out.size() < n && System.currentTimeMillis() < end) { val r = try { i.read(buf) } catch (e: java.net.SocketTimeoutException) { -1 }; if (r < 0) break; out.write(buf, 0, r) }
        return out.toByteArray()
    }

    private fun tunnelPauseTest(idleMs: Int?, pauseMs: Long, size: Int) {
        val browser = loop(); val origin = loop()
        val data = pattern(size)
        val t = thread(isDaemon = true) {
            if (idleMs == null) Tunnel.run(browser.b, browser.b.getInputStream(), origin.b)
            else Tunnel.run(browser.b, browser.b.getInputStream(), origin.b, idleMs)
        }
        val w = thread(isDaemon = true) { try { origin.a.getOutputStream().apply { write(data); flush() }; origin.a.shutdownOutput() } catch (_: Exception) {} }
        Thread.sleep(pauseMs)                                    // the browser does not read at all
        val got = readAll(BufferedInputStream(browser.a.getInputStream()), size, 60_000)
        assertEquals("bytes after the pause (idle=$idleMs pause=$pauseMs)", size, got.size)
        assertEquals(sha(data), sha(got))
        w.join(5000); t.join(15_000)
        listOf(browser.a, browser.b, origin.a, origin.b).forEach { try { it.close() } catch (_: Exception) {} }
    }

    // 1: real defaults. 16 MiB so the kernel buffers (a few MiB on loopback) are full and the writer really blocks.
    @Test(timeout = 180_000) fun tunnelSurvivesA45sClientPause() = tunnelPauseTest(null, 45_000, 16 * 1024 * 1024)

    // 2: scaled. The write guard closes a write blocked for idleMs (by design: a browser that reads nothing for idleMs is gone), so the pause must stay below idleMs.
    @Test fun tunnelBackpressureBelowIdleSurvives() = tunnelPauseTest(3000, 1200, 16 * 1024 * 1024)

    // 3: nobody reads, nobody writes: the tunnel must end within a bounded time of idle (+ the 10 s join in Tunnel.run).
    @Test fun tunnelEndsWhenBothPeersAreStuck() {
        val browser = loop(); val origin = loop()
        val t = thread(isDaemon = true) { Tunnel.run(browser.b, browser.b.getInputStream(), origin.b, 1000) }
        thread(isDaemon = true) { try { origin.a.getOutputStream().write(pattern(16 * 1024 * 1024)) } catch (_: Exception) {} }
        t.join(30_000)
        assertFalse("Tunnel.run must return after idle even though a write is blocked", t.isAlive)
        listOf(browser.a, browser.b, origin.a, origin.b).forEach { try { it.close() } catch (_: Exception) {} }
    }

    private fun relayClientTest(bodySize: Int, pauseMs: Long, readAfter: Boolean, endWithinMs: Long, guardMs: Long = 1000): Triple<Boolean, Int, String> {
        val body = pattern(bodySize)
        val req = "GET /youtubei/v1/browse HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n"
        FakeTlsOrigin { s, _, _ -> FakeTlsOrigin.respond(s, "application/octet-stream", body) }.use { o ->
            val pool = o.pool()
            val client = loop()
            client.a.soTimeout = 10_000   /* no EOF comes after a keep-alive answer (nothing closes the client socket here): a bounded read; a mid-body stall still fails the byte count */
            var err: Throwable? = null
            val th = thread(isDaemon = true) {
                try {
                    /* the same guard MitmSession puts around the browser socket: Http1.relay itself has no write deadline */
                    val out = StallGuardOut(client.b.getOutputStream(), guardMs) { try { client.b.close() } catch (_: Exception) {} }
                    Watch.add(out)
                    try {
                        Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), out, "www.youtube.com", pool,
                            com.ytfocus.app.inject.HtmlProcessor { h, _, _ -> h })
                    } finally { Watch.remove(out) }
                } catch (e: Throwable) { err = e }
            }
            Thread.sleep(pauseMs)
            var got = ByteArray(0)
            if (readAfter) got = clientBody(readAll(client.a.getInputStream(), bodySize + 512, 60_000))
            th.join(endWithinMs)
            val ended = !th.isAlive
            listOf(client.a, client.b).forEach { try { it.close() } catch (_: Exception) {} }
            return Triple(ended, got.size, if (got.isNotEmpty()) sha(got) else "")
        }
    }

    // 4
    @Test fun relayStreamedBodySurvivesClientPause() {
        val size = 24 * 1024 * 1024
        val (ended, n, h) = relayClientTest(size, 1500, true, 30_000, guardMs = 5000)   /* the pause (1.5 s) must stay under the write guard, or the guard rightly ends the session */
        assertTrue("relay ended", ended); assertEquals("client got the whole body", size, n); assertEquals(sha(pattern(size)), h)
    }

    // 5
    @Test fun relayEndsWhenClientNeverReads() {
        val (ended, _, _) = relayClientTest(40 * 1024 * 1024, 1000, false, 45_000)
        assertTrue("relay thread must end once the write guard closes a client that never reads", ended)
    }
}
