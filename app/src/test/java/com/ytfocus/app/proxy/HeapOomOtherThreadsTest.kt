package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * Heap OutOfMemoryError at the other thread boundaries (the proxy handler and the bridge worker are in HeapOomBoundaryTest). An uncaught Error on any
 * thread ends the app process. Source pins (whitespace stripped); NOT COMPILED, NOT RUN. Already covered elsewhere and not changed: the tun and proxy
 * threads catch Throwable and recover, Watch.every catches Throwable, the UDP sweep and the origin warm-up use runCatching.
 * Left alone on purpose: ytfocus-recover and ytfocus-netchange (a half-done tearDown or rebuild after an Error is not safe to continue; a restart by the watchdog is).
 */
class HeapOomOtherThreadsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun src(p: String) = listOf(File("src/main/java/com/ytfocus/app/$p"), File("app/src/main/java/com/ytfocus/app/$p")).first { it.isFile }.readText().filterNot { it.isWhitespace() }
    private fun after(s: String, marker: String, len: Int): String { val i = s.indexOf(marker); assertTrue("missing $marker", i >= 0); return s.substring(i, minOf(s.length, i + len)) }

    @Test fun dnsPoolTaskCatchesHeapOom() {
        val b = after(src("vpn/YtVpnService.kt"), "try{pool.execute{try{", 3000)
        assertTrue(b.contains("}catch(_:OutOfMemoryError){logDnsFail(\"outofmemory\")}"))
        assertTrue("before the rejected-execution catch", b.indexOf("catch(_:OutOfMemoryError)") < b.indexOf("catch(_:java.util.concurrent.RejectedExecutionException)"))
    }

    @Test fun udpReaderEndsItsFlowOnHeapOom() {
        val b = after(src("vpn/YtVpnService.kt"), "sock.receive(dp)", 900)
        assertTrue(b.contains("catch(_:OutOfMemoryError){try{flow.sock.close()}"))
    }

    @Test fun networkPollEndsQuietlyOnHeapOom() {
        val b = after(src("vpn/YtVpnService.kt"), "ytfocus-netpoll", 1200)
        assertTrue(b.contains("catch(_:OutOfMemoryError){Log.w(TAG,\"networkpollstopped:outofmemory\")}"))
    }

    @Test fun bridgeUploadPumpResetsTheFlowOnHeapOom() {
        val b = after(src("vpn/TcpBridge.kt"), "valpumpUp=Thread({", 1200)
        val oom = b.indexOf("catch(_:OutOfMemoryError){try{if(!f.dead)sendFinAndRst(f)elsekill(f)}catch(_:Throwable){}")
        assertTrue(oom > 0)
        assertTrue("the plain Exception catch is still there", b.indexOf("catch(e:Exception){if(!f.dead)sendFinAndRst(f,", oom) > oom)
    }

    @Test fun tunnelDirectionsEndOnHeapOomAndStillShutDown() {
        val b = after(src("proxy/Tunnel.kt"), "privatefuntransfer(", 1500)
        val oom = b.indexOf("catch(_:OutOfMemoryError){")
        assertTrue(oom > 0 && b.indexOf("try{dstSock.shutdownOutput()", oom) > oom)
    }

    @Test fun prewarmThreadSkipsOnAnyThrowable() {
        val b = after(src("proxy/ProxyServer.kt"), "thread(isDaemon=true,name=\"ytf-prewarm\"){", 600)
        assertTrue(b.contains("catch(e:Throwable){ProxyLog.w(\"prewarmskipped:\"+e.javaClass.simpleName)}"))
    }
}
