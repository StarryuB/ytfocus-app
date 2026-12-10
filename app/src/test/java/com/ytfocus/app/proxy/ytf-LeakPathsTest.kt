package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

/* Resource leaks on error paths: a socket whose connect failed, live connections at stop(), the tunnel count after every branch. */
class LeakPathsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun socketIsClosedWhenItsSetupFails() {
        val s = Socket()
        try { s.openOrClose { throw IOException("connect refused") }; fail("must rethrow") } catch (_: IOException) {}
        assertTrue("a failed connect left its file descriptor open", s.isClosed)
    }
    @Test fun socketStaysOpenWhenSetupWorks() {
        val srv = ServerSocket(0)
        val s = Socket().openOrClose { it.connect(InetSocketAddress("127.0.0.1", srv.localPort), 1000) }
        assertFalse(s.isClosed); s.close(); srv.close()
    }

    @Test fun originConnectFailureClosesItsSocket() {
        val used = Socket()
        val pool = OriginPool(protect = {}, route = { _, _ -> InetSocketAddress("127.0.0.1", 1) }, newSocket = { used })
        try { pool.connect("www.youtube.com", 443); fail("connect to a closed port must fail") } catch (_: Exception) {}
        assertTrue("OriginPool.connect leaked the plain socket", used.isClosed)
    }

    @Test fun stopEndsLiveConnections() {
        val live = LiveSockets()
        val srv = ServerSocket(0)
        val a = Socket("127.0.0.1", srv.localPort); val b = Socket("127.0.0.1", srv.localPort)
        live.add(a); live.add(b); live.remove(b)
        assertEquals(1, live.size)
        live.closeAll()
        assertTrue("stop() must end running connections", a.isClosed)
        assertFalse("a finished connection is not tracked any more", b.isClosed)
        b.close(); srv.close()
    }

    @Test fun tunnelCountReturnsToZeroOnEveryBranch() {
        val l = TunnelLimiter(3)
        fun sock() = Socket()
        assertTrue(guardedTunnel(l, sock()) { })                                                        /* normal end */
        try { guardedTunnel(l, sock()) { throw IOException("origin reset") } } catch (_: IOException) {}   /* error inside */
        try { guardedTunnel(l, sock()) { throw java.net.SocketTimeoutException() } } catch (_: Exception) {} /* timeout */
        try { guardedTunnel(l, sock()) { throw ForgeFailed(RuntimeException("x")) } } catch (_: ForgeFailed) {}
        assertEquals(0, l.active)
        val held = List(3) { l.tryAcquire() }
        assertFalse(guardedTunnel(l, sock()) { fail("refused tunnel must not run") })                    /* refused */
        assertEquals("a refused tunnel must not change the count", 3, l.active)
        repeat(3) { l.release() }; assertEquals(0, l.active); assertTrue(held.all { it })
    }
}
