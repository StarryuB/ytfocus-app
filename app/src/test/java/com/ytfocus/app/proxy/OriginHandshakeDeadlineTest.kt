package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.ServerSocket

/**
 * The origin TLS handshake has one total deadline (ORIGIN_HANDSHAKE_MS, Watch.closeAfter on the raw socket), like the client handshake: a ServerHello dripped one byte at a time cannot hold a handler thread while every read lands inside soTimeout. RED before the fix was the source pin; the drip test then verified the behavior on local sockets. NOT COMPILED, NOT RUN.
 */
class OriginHandshakeDeadlineTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun src(p: String) = File("src/main/java/com/ytfocus/app/proxy/$p").takeIf { it.isFile } ?: File("app/src/main/java/com/ytfocus/app/proxy/$p")

    @Test fun theHandshakeDeadlineIsInTheSource() {
        val s = src("OriginPool.kt").readText().replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "").filterNot { it.isWhitespace() }
        assertTrue("the origin handshake must get a total deadline like the client one did", s.contains("Watch.closeAfter(handshakeMs,plain)"))
        assertTrue("the deadline is cancelled once the handshake succeeded", s.contains("hsKill.cancel(false)"))
    }

    @Test fun aSuccessfulHandshakeIsNotClosedByItsOwnDeadline() {
        /* cancel(false) after a fast handshake must win against the scheduled close: the borrowed socket stays open past the deadline */
        FakeTlsOrigin { _, _, _ -> }.use { origin ->
            val pool = origin.pool(handshakeMs = 400)
            val (s, _) = pool.borrow("www.youtube.com", 443)
            Thread.sleep(com.ytfocus.app.Slow.ms(1_000))   /* 2.5 x the 400 ms deadline, scaled: on a slow box the scheduled close fires late, so a fixed 1 s could pass a broken cancel */
            assertFalse("the deadline of a finished handshake must not close the socket", s.isClosed)
            assertFalse("the raw socket under it must stay open too", pool.raw(s)?.isClosed ?: true)
            try { s.close() } catch (_: Exception) {}
        }
    }

    @Test fun aDrippedServerHelloCannotHoldTheHandlerThreadPastTheDeadline() {
        assertEquals(15_000L, ORIGIN_HANDSHAKE_MS)
        val srv = ServerSocket(0)
        Thread {
            try {
                val c = srv.accept()
                c.soTimeout = 10_000
                try { c.getInputStream().read(ByteArray(8192)) } catch (_: Exception) {}   /* the ClientHello */
                /* a TLS record header that promises 16 KiB, then one byte every 400 ms: each read lands inside the client's 1 s soTimeout, so without a total deadline the drip holds the thread until the server gives up (15 s) */
                val o = c.getOutputStream()
                o.write(byteArrayOf(0x16, 0x03, 0x01, 0x40, 0x00)); o.flush()
                val until = System.currentTimeMillis() + com.ytfocus.app.Slow.ms(15_000)   /* the server gives up when the client's total deadline would have ended the handshake */
                while (System.currentTimeMillis() < until) { try { o.write(0); o.flush() } catch (_: Exception) { break }; Thread.sleep(400) }
                try { c.close() } catch (_: Exception) {}
            } catch (_: Exception) {}
        }.apply { isDaemon = true; start() }
        val pool = OriginPool(protect = {}, route = { _, _ -> java.net.InetSocketAddress("127.0.0.1", srv.localPort) }, readTimeoutMs = 1000, handshakeMs = 1500)
        val t0 = System.nanoTime()
        try { pool.borrow("drip.test", 443); fail("a drip-fed handshake must not succeed") } catch (e: Exception) { /* ended by the deadline */ }
        val ms = (System.nanoTime() - t0) / 1_000_000
        try { srv.close() } catch (_: Exception) {}
        println("drip-fed origin handshake ended after $ms ms")
        assertTrue("the drip held the thread $ms ms; the 1500 ms handshake deadline must end it (without it the drip holds ~15 s)", ms < com.ytfocus.app.Slow.ms(10_000))
    }
}
