package com.ytfocus.app.proxy

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Trace (static, ProxyServer.kt stop(), OriginPool.kt): stop() cancels idleSweep, closes the live client sockets and shuts the handler pool,
 * but never touches OriginPool. Its idle origin TLS sockets (up to MAX_IDLE_TOTAL) and any warm-up that finishes later stay open and unswept
 * after Stop, until the pool object is collected. Product gap (resource kept after Stop), not a wrong test.
 * RED: stop() must call origins.shutdown(), and shutdown() must end the idle sockets without a blocking TLS close (raw socket first, because
 * proxy.stop() runs inside tearDown, which the Stop intent runs on the main thread).
 * Expected at this commit: both tests FAIL (stop() has no origins.shutdown(); OriginPool has no shutdown()). NOT compiled, NOT run.
 */
class StopOriginsPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @Test fun stopShutsTheOriginPool() {
        val stop = SrcPin.between(SrcPin.flatOf("src/main/java/com/ytfocus/app/proxy/ProxyServer.kt"), "funstop(){", "privatevallive=LiveSockets()")
        assertTrue("stop() must end the origin pool", stop.contains("origins.shutdown()"))
        assertTrue("after the live sockets are closed", stop.indexOf("origins.shutdown()") > stop.indexOf("live.closeAll()"))
    }

    @Test fun shutdownClosesRawFirstAndBumpsGeneration() {
        val body = SrcPin.between(SrcPin.flatOf("src/main/java/com/ytfocus/app/proxy/OriginPool.kt"), "funshutdown(){", "funidleCount()")
        assertTrue(body.contains("synchronized(this){generation++"))
        assertTrue(body.contains("idle.clear()"))
        val raw = body.indexOf("raw(it)?.close()")
        assertTrue("the raw socket is closed before the TLS socket", raw >= 0 && body.indexOf("it.close()", raw + 5) > raw)
    }
}
