package com.ytfocus.app.proxy

import com.ytfocus.app.inject.HtmlProcessor
import org.junit.Assert.*
import org.junit.Test
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.io.File
import java.io.OutputStream
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Slow-peer (slowloris / slow-read) holes. A per-read soTimeout is reset by every byte, so a peer that moves one byte
 * inside each timeout holds a thread and a socket for as long as it likes. Each test names the real hole it pins.
 */
class ProxySlowTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    /** A client that sends one byte every [gapMs] and, after [giveUpMs], hangs up (so a missing deadline fails the assert instead of hanging the suite). */
    private class Dribble(val bytes: ByteArray, val gapMs: Long, val giveUpMs: Long) : InputStream() {
        private val t0 = System.currentTimeMillis(); private var i = 0
        override fun read(): Int {
            if (System.currentTimeMillis() - t0 > giveUpMs) return -1
            Thread.sleep(gapMs)
            return bytes[i++ % bytes.size].toInt() and 0xFF
        }
        override fun read(b: ByteArray, off: Int, len: Int): Int { if (len == 0) return 0; val c = read(); if (c < 0) return -1; b[off] = c.toByte(); return 1 }   /* one byte per call, like a real dribble */
    }

    /**
     * HOLE 1: Http1.relay reads the request line and headers of every keep-alive request with no total deadline (readHeaders,
     * Http1.kt: only the per-read soTimeout of MITM_IDLE_MS = 120 s). One header byte per 119 s keeps a pool thread for
     * up to MAX_HEADERS * line bytes * 119 s. The plain-CONNECT head already has HEAD_TOTAL_MS (readRequestHead); the MITM head has none.
     */
    @Test fun mitmRequestHeadThatDribblesIsCutByTheTotalHeadDeadline() {
        val head = "GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\n" + "X-Pad: 1\r\n".repeat(90)   /* never the blank line: the head stays open */
        val inp = BufferedInputStream(Dribble(head.toByteArray(), gapMs = 250, giveUpMs = HEAD_TOTAL_MS + 10_000))
        val out = ByteArrayOutputStream()
        val pool = OriginPool(protect = {}, route = { _, _ -> throw AssertionError("a request that never finished its head must not open an origin connection") })
        val t0 = System.currentTimeMillis()
        val keep = Http1.relay(inp, out, "www.youtube.com", pool, HtmlProcessor { h, _, _ -> h })
        val took = System.currentTimeMillis() - t0
        assertFalse(keep)
        assertTrue("the head must end by HEAD_TOTAL_MS ($HEAD_TOTAL_MS ms) + one read; it ran $took ms until the dribbler gave up (the slack scales with the machine)", took <= HEAD_TOTAL_MS + com.ytfocus.app.Slow.ms(3_000))
    }

    /**
     * HOLE 2: Tunnel.transfer's idle check runs only in the catch of a read timeout. When the browser stops READING while
     * the origin keeps sending, the main thread blocks in dst.write (a Socket write has no timeout) and never reaches the
     * check, so the tunnel never ends: the thread, two sockets and one of the 256 tunnel slots are held until the browser
     * closes. "No byte moved in either direction for idleMs" is Tunnel's own definition of dead; a stalled write is that.
     */
    @Test fun tunnelEndsWhenTheBrowserStopsReadingWhileTheOriginKeepsSending() {
        fun link(): Pair<Socket, Socket> = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")).use { s -> val a = Socket("127.0.0.1", s.localPort); a to s.accept() }
        val (browser, proxyClient) = link()
        val (proxyUp, origin) = link()
        val sender = thread(isDaemon = true) { try { val chunk = ByteArray(256 * 1024); repeat(512) { origin.getOutputStream().write(chunk) } } catch (_: Exception) {} }   /* up to 128 MiB: far over any socket buffer */
        val t = thread(isDaemon = true) { Tunnel.run(proxyClient, proxyClient.inputStream, proxyUp, idleMs = 700) }
        try {
            Thread.sleep(3_000)   /* the browser never calls read(): the buffers fill and the write blocks */
            t.join(8_000)
            assertFalse("the tunnel must end after idleMs of no progress even with a blocked write; still alive 11 s in", t.isAlive)
        } finally { runCatching { browser.close() }; runCatching { origin.close() }; runCatching { proxyClient.close() }; runCatching { proxyUp.close() }; sender.join(3_000) }
    }

    private val injector = HtmlProcessor { h, _, _ -> h }
    private fun noOrigin(called: AtomicBoolean) = OriginPool(protect = {}, route = { _, _ -> called.set(true); throw java.io.IOException("no origin in this test") })

    /**
     * HOLE 5: mitmServe's handshake has soTimeout = handshakeMs PER READ. A ClientHello record that arrives one byte per
     * 300 ms (record header says 255 bytes) never times out a read, so the thread waits ~76 s here and for hours with a longer gap.
     * The handshake must end by handshakeMs in total.
     */
    @Test fun aDribbledTlsHandshakeEndsAtTheTotalHandshakeDeadline() {
        val dir = java.nio.file.Files.createTempDirectory("ytf-slow").toFile()
        val certs = Certs(generateCa(dir, File(dir, "k"), File(dir, "c")))
        ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")).use { srv ->
            var took = -1L; var err: Throwable? = null
            val t = thread(isDaemon = true) {
                val c = srv.accept(); val t0 = System.currentTimeMillis()
                try { mitmServe(c, "www.youtube.com", certs, noOrigin(AtomicBoolean()), injector, handshakeMs = 1_000, warmOrigin = false) } catch (e: Throwable) { err = e } finally { took = System.currentTimeMillis() - t0; runCatching { c.close() } }
            }
            val cl = Socket("127.0.0.1", srv.localPort)
            val o = cl.getOutputStream()
            try {
                o.write(byteArrayOf(0x16, 0x03, 0x01, 0x00, 0xFF.toByte(), 0x01)); o.flush()
                val end = System.currentTimeMillis() + 12_000
                while (t.isAlive && System.currentTimeMillis() < end) { Thread.sleep(300); try { o.write(0); o.flush() } catch (_: Exception) { break } }
            } finally { runCatching { cl.close() } }
            t.join(5_000)
            assertNotNull("the handshake must fail", err)
            assertTrue("handshakeMs is 1000: the handshake ran $took ms (the dribbler hung up at ~12 s; the bound scales with the machine)", took in 0..com.ytfocus.app.Slow.ms(4_000))
        }
    }

    /**
     * HOLE 6a: a buffered request body is read with no total deadline (readN, per-read soTimeout only). One byte per 250 ms
     * of a 100-byte body must end at limits.bodyMs.
     */
    @Test fun aRequestBodyThatDribblesEndsAtTheTotalBodyDeadline() {
        val head = "POST /youtubei/v1/browse HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: 100\r\n\r\n"
        val inp = BufferedInputStream(java.io.SequenceInputStream(head.toByteArray().inputStream(), Dribble(ByteArray(100) { 'x'.code.toByte() }, gapMs = 250, giveUpMs = 12_000)))
        val called = AtomicBoolean()
        val t0 = System.currentTimeMillis()
        val keep = Http1.relay(inp, ByteArrayOutputStream(), "www.youtube.com", noOrigin(called), injector, Http1.Limits(headMs = HEAD_TOTAL_MS, bodyMs = 1_500))
        val took = System.currentTimeMillis() - t0
        assertFalse(keep); assertFalse("an unfinished body is never sent upstream", called.get())
        assertTrue("bodyMs is 1500: the body read ran $took ms", took <= com.ytfocus.app.Slow.ms(6_000))
    }

    /** HOLE 6a, response side: the wrapper that bounds a buffered origin body in total, however slowly the bytes arrive. */
    @Test fun deadlineInStopsADribblingSourceAtTheTotalDeadline() {
        val src = Dribble(ByteArray(10) { 'y'.code.toByte() }, gapMs = 200, giveUpMs = 10_000)
        val din = Http1.DeadlineIn(src, Http1.Deadline(1_000))
        val t0 = System.currentTimeMillis()
        try { while (din.read() != -1) { }; fail("must throw SocketTimeoutException, the source just ended") } catch (e: java.net.SocketTimeoutException) { }
        assertTrue("ran ${System.currentTimeMillis() - t0} ms", System.currentTimeMillis() - t0 <= com.ytfocus.app.Slow.ms(2_500))
    }

    /**
     * HOLES 2 and 6b, the mechanism: a write that blocks (a peer that does not read) is ended by a watchdog that runs [onStall]
     * after stallMs; a Socket write has no timeout of its own. A write that returns promptly never fires it.
     */
    @Test fun stallGuardFiresOnABlockedWriteAndNotOnFastOnes() {
        val gate = java.util.concurrent.CountDownLatch(1)
        val blocking = object : OutputStream() { override fun write(b: Int) { gate.await() } }
        val fired = AtomicBoolean()
        val g = StallGuardOut(blocking, 700) { fired.set(true); gate.countDown() }
        Watch.add(g)
        try {
            val t0 = System.currentTimeMillis()
            g.write(1)                         /* blocks until the watchdog fires onStall, which opens the gate */
            assertTrue("fired", fired.get()); assertTrue("ended in ${System.currentTimeMillis() - t0} ms", System.currentTimeMillis() - t0 <= com.ytfocus.app.Slow.ms(4_000))
        } finally { Watch.remove(g) }
        val quiet = AtomicBoolean(); val fast = StallGuardOut(ByteArrayOutputStream(), 300) { quiet.set(true) }
        Watch.add(fast)
        try { repeat(50) { fast.write(it) }; Thread.sleep(1_500); assertFalse("an idle guard (no write in progress) must not fire", quiet.get()) } finally { Watch.remove(fast) }
    }

    /** HOLE 4: a thread pool with a ceiling. A connection the pool cannot take is closed and the accept loop goes on (it used to end the whole proxy on RejectedExecutionException). */
    @Test fun submitOrCloseClosesTheExtraConnectionAndDoesNotThrow() {
        val pool = ThreadPoolExecutor(0, 1, 60, TimeUnit.SECONDS, SynchronousQueue())
        val gate = java.util.concurrent.CountDownLatch(1)
        ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")).use { srv ->
            fun sock(): Socket { Socket("127.0.0.1", srv.localPort).also { /* keep open */ }; return srv.accept() }
            val a = sock(); val b = sock()
            try {
                assertTrue(submitOrClose(pool, a) { gate.await() })
                assertFalse("the pool is full", submitOrClose(pool, b) { fail("must not run") })
                assertTrue("the refused connection is closed", b.isClosed); assertFalse(a.isClosed)
            } finally { gate.countDown(); pool.shutdownNow() }
        }
    }

    /** HOLE 4: MITM sessions are capped at MAX_MITM_SESSIONS (64): the 65th is closed at once (guardedTunnel is the same limiter the tunnels use). ProxyServer itself needs a VpnService, so the wiring is not unit-testable. */
    @Test fun theSixtyFifthMitmSessionIsRefusedAndClosed() {
        assertEquals(64, MAX_MITM_SESSIONS)
        val lim = TunnelLimiter(MAX_MITM_SESSIONS)
        val gate = java.util.concurrent.CountDownLatch(1)
        ServerSocket(0, 100, InetAddress.getByName("127.0.0.1")).use { srv ->
            val ths = (1..MAX_MITM_SESSIONS).map { thread(isDaemon = true) { val c = Socket("127.0.0.1", srv.localPort); guardedTunnel(lim, c) { gate.await() }; c.close() } }
            val t0 = System.currentTimeMillis(); while (lim.active < MAX_MITM_SESSIONS && System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(10_000)) Thread.sleep(20)
            assertEquals(MAX_MITM_SESSIONS, lim.active)
            val extra = Socket("127.0.0.1", srv.localPort)
            assertFalse(guardedTunnel(lim, extra) { fail("the 65th session must not run") }); assertTrue(extra.isClosed)
            gate.countDown(); ths.forEach { it.join(5_000) }
        }
    }

    /**
     * A streamed upload (Content-Length over 1 MiB) has no total deadline (a legitimate upload can take long) but must not wait
     * longer than Limits.uploadIdleMs (60 s) for the NEXT byte: relay asks the caller to lower the socket read timeout for the body and to restore it after.
     */
    @Test fun aStreamedUploadLowersTheReadTimeoutToSixtySecondsAndRestoresIt() {
        val rec = mutableListOf<Int?>()
        assertEquals(60_000L, Http1.Limits().uploadIdleMs)
        val body = "x".repeat((Http1.STREAM_REQ_MIN + 1000).toInt())
        val req = "POST /upload HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: ${body.length}\r\n\r\n$body"
        val called = AtomicBoolean()
        Http1.relay(BufferedInputStream(req.toByteArray().inputStream()), ByteArrayOutputStream(), "www.youtube.com", noOrigin(called), injector, Http1.Limits(), { rec.add(it) })
        assertEquals("the origin is unreachable here: the upload is attempted, so the timeout was set and then restored", listOf<Int?>(60_000, null), rec)
    }
}
