package com.ytfocus.app.proxy

import com.ytfocus.app.vpn.TcpBridge
import com.ytfocus.app.vpn.YtVpnService
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/* Thread and file-descriptor ceilings from the constants (flows 256, tunnels 128, UDP 64, handler margin 64, DNS queue 32), and the refusal of one connection when no thread can be started. UNRUN. */
class ThreadFdCeilingTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val MISC_THREADS = 12     /* counted from the code in docs/THREADS.md: 8 named threads at most at once + 4 coroutine workers (that part is an estimate) */
    private val EXTRA_THREADS = 4 + OriginPool.MAX_WARMING /* 4 name-lookup threads (BoundedDns, ytf-dns-N) + origin warm-up threads (ytf-warm-HOST) at their cap, see docs/THREADS.md */
    private val MISC_FDS = 100        /* tun fd, listening socket, DataStore, logs, assets: an estimate */

    /** Bridge flow = a worker + an upload pump thread; proxy side = one handler thread (<= MAX_HANDLER_THREADS, tunnel and MITM included); a blind tunnel also has "tunnel-up"; UDP flow = a reader thread; DNS pool; misc. */
    private fun threadCeiling() = TcpBridge.MAX_FLOWS * 2 + MAX_HANDLER_THREADS + MAX_TUNNELS + YtVpnService.MAX_UDP_FLOWS + YtVpnService.DNS_THREADS + MISC_THREADS + EXTRA_THREADS
    /** Per bridge flow: bridge-to-proxy loopback pair (2 fds) + the origin socket (1) = 3; a direct proxy connection (no bridge) 2 (socket + origin). UDP flow 1, queued/running DNS query 1. Plus the sockets that are open with no flow: idle pooled origins (OriginPool.MAX_IDLE_TOTAL) and warm-up connects (OriginPool.MAX_WARMING). */
    private fun fdCeiling() = TcpBridge.MAX_FLOWS * 3 + (MAX_HANDLER_THREADS - TcpBridge.MAX_FLOWS) * 2 + YtVpnService.MAX_UDP_FLOWS + YtVpnService.DNS_THREADS + YtVpnService.DNS_QUEUE + MISC_FDS + OriginPool.MAX_IDLE_TOTAL + OriginPool.MAX_WARMING

    @Test fun handlerPoolCoversTunnelsAndMitmPlusMargin() {
        assertEquals(256, TcpBridge.MAX_FLOWS); assertEquals(128, MAX_TUNNELS); assertEquals(64, YtVpnService.MAX_UDP_FLOWS)
        assertEquals(128 + 64 + 64, MAX_HANDLER_THREADS); assertEquals(32, YtVpnService.DNS_QUEUE)
        assertTrue("every bridge flow needs a handler", MAX_HANDLER_THREADS >= TcpBridge.MAX_FLOWS)
        assertEquals(64, MAX_MITM_SESSIONS)
    }

    @Test fun threadCeilingIs988AndItsStackReservationIsKnown() {
        assertEquals(512 + 256 + 128 + 64 + 8 + 12 + 4 + OriginPool.MAX_WARMING, threadCeiling())
        assertEquals(988, threadCeiling())
        /* 1 MiB of address space per Java thread (the ART default; assumption, not measured here) */
        assertEquals(988L, threadCeiling() * 1L)
        assertTrue("thread ceiling grew: re-check the address-space reservation in docs/MEMORY.md", threadCeiling() < 1000)
    }

    @Test fun fdCeilingIs1008() {
        assertEquals(256 * 3 + 0 * 2 + 64 + 8 + 32 + 100 + OriginPool.MAX_IDLE_TOTAL + OriginPool.MAX_WARMING, fdCeiling())
        assertEquals(1008, fdCeiling())
        assertTrue("fits Android's usual 32768 soft limit by a wide margin", fdCeiling() < 32768 / 10)
        assertTrue("the model stays under an old 1024 soft limit by 16 only; the app baseline (apk, dex, binder, logs) sits inside MISC_FDS, an estimate", fdCeiling() < 1024)
    }

    @Test fun theFdCeilingCountsIdlePooledOriginsAndWarmConnects() {
        /* an idle pooled TLS socket (up to OriginPool.MAX_IDLE_TOTAL) and a warm-up connect (up to OriginPool.MAX_WARMING)
           are open FDs while every flow is active; a ceiling that does not charge them undercounts the worst case */
        assertEquals(256 * 3 + 0 * 2 + 64 + 8 + 32 + 100 + OriginPool.MAX_IDLE_TOTAL + OriginPool.MAX_WARMING, fdCeiling())
    }

    @Test fun theThreadCeilingCountsWarmUpThreadsAtTheirCap() {
        /* MitmSession warms one origin per MITM'd host (MitmSession.kt:26), so "2 at proxy start" undercounts:
           64 sessions to 64 distinct *.youtube.com hosts keep one warm thread each until the cap */
        assertEquals(512 + 256 + 128 + 64 + 8 + 12 + 4 + OriginPool.MAX_WARMING, threadCeiling())
        assertTrue("the corrected thread ceiling stays under 1000", threadCeiling() < 1000)
    }

    @Test fun threadStartFailureIsRecognisedOnlyForThreads() {
        assertTrue(isThreadStartFailure(OutOfMemoryError("pthread_create (1040KB stack) failed: Try again")))
        assertTrue(isThreadStartFailure(OutOfMemoryError("unable to create native thread: possibly out of memory or process/resource limits reached")))
        assertFalse(isThreadStartFailure(OutOfMemoryError("Failed to allocate a 1048592 byte allocation with 100 free bytes")))
        assertFalse(isThreadStartFailure(OutOfMemoryError()))
        assertFalse(isThreadStartFailure(RuntimeException("pthread_create")))
    }

    @Test fun acceptLoopRefusesTheConnectionThatHasNoThreadAndKeepsListening() {
        val server = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val got = CopyOnWriteArrayList<Int>(); val second = CountDownLatch(1); var n = 0
        val t = thread { acceptLoop(server, { c ->
            n++
            if (n == 1) throw OutOfMemoryError("pthread_create (1040KB stack) failed: Try again")
            got.add(n); c.close(); second.countDown()
        }, retryDelayMs = 1) }
        try {
            Socket(InetAddress.getByName("127.0.0.1"), server.localPort).close()
            Socket(InetAddress.getByName("127.0.0.1"), server.localPort).close()
            assertTrue("the loop went on and served the next connection", second.await(5, TimeUnit.SECONDS))
            assertEquals(listOf(2), got.toList())
        } finally { server.close(); t.join(5_000) }
    }

    @Test fun aHeapOutOfMemoryErrorIsNotSwallowedByTheAcceptLoop() {
        val server = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        var thrown: Throwable? = null
        val t = thread { try { acceptLoop(server, { throw OutOfMemoryError("Failed to allocate a 1048592 byte allocation") }, retryDelayMs = 1) } catch (e: Throwable) { thrown = e } }
        try {
            Socket(InetAddress.getByName("127.0.0.1"), server.localPort).close()
            t.join(5_000)
            assertTrue("rethrown", thrown is OutOfMemoryError)
        } finally { server.close() }
    }
}
