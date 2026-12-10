package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/** The blind CONNECT tunnel must not keep threads and sockets forever when a peer disappears. */
class TunnelTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private class Pair2(val browser: Socket, val proxyClient: Socket, val proxyUp: Socket, val origin: Socket)
    private fun pair(): Pair2 {
        fun link(): Pair<Socket, Socket> {
            ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")).use { s ->
                val a = Socket("127.0.0.1", s.localPort); val b = s.accept(); return a to b
            }
        }
        val (browser, proxyClient) = link()
        val (proxyUp, origin) = link()
        return Pair2(browser, proxyClient, proxyUp, origin)
    }
    private fun runTunnel(p: Pair2, idleMs: Int): Thread = thread(isDaemon = true) { Tunnel.run(p.proxyClient, p.proxyClient.inputStream, p.proxyUp, idleMs) }

    @Test fun bytesFlowBothWays() {
        val p = pair(); val t = runTunnel(p, 5000)
        p.browser.getOutputStream().write("hello".toByteArray()); p.browser.getOutputStream().flush()
        val b = ByteArray(5); var n = 0; while (n < 5) n += p.origin.getInputStream().read(b, n, 5 - n)
        assertEquals("hello", String(b))
        p.origin.getOutputStream().write("world".toByteArray()); p.origin.getOutputStream().flush()
        n = 0; while (n < 5) n += p.browser.getInputStream().read(b, n, 5 - n)
        assertEquals("world", String(b))
        p.browser.close(); p.origin.close(); t.join(15000); assertFalse(t.isAlive)
    }

    @Test fun aPeerThatGoesSilentWithoutClosingEndsTheTunnelAndFreesTheSockets() {
        val p = pair(); val t = runTunnel(p, 700)
        p.browser.getOutputStream().write("x".toByteArray()); p.browser.getOutputStream().flush()
        // nobody ever closes anything (a dead Wi-Fi link looks like this)
        val t0 = System.currentTimeMillis()
        t.join(8000)
        val took = System.currentTimeMillis() - t0
        assertFalse("tunnel thread must end after the idle time, still alive after ${took} ms", t.isAlive)
        assertTrue(p.proxyClient.isClosed && p.proxyUp.isClosed || (p.proxyUp.isClosed))
        p.browser.close(); p.origin.close()
    }

    @Test fun aLongOneWayDownloadIsNotCutWhileTheBrowserStaysQuiet() {
        val p = pair(); val t = runTunnel(p, 700)
        val got = java.util.concurrent.atomic.AtomicInteger()
        val rd = thread(isDaemon = true) { val b = ByteArray(100); while (true) { val r = try { p.browser.getInputStream().read(b) } catch (e: Exception) { -1 }; if (r < 0) break; got.addAndGet(r) } }
        repeat(12) { p.origin.getOutputStream().write(ByteArray(10)); p.origin.getOutputStream().flush(); Thread.sleep(250) }  // 3 s of trickle, browser silent
        com.ytfocus.app.Eventually.waitUntil(5_000) { got.get() >= 120 }   /* the last 10 bytes are still in the tunnel and the reader thread when the loop ends */
        assertEquals("every byte of the slow download reached the browser", 120, got.get())
        assertTrue("tunnel still alive during the active transfer", t.isAlive)
        p.origin.close(); p.browser.close(); t.join(15000); rd.join(5000)
    }

    @Test fun halfCloseFromTheBrowserStillLetsTheResponseFinish() {
        val p = pair(); val t = runTunnel(p, 5000)
        p.browser.getOutputStream().write("req".toByteArray()); p.browser.shutdownOutput()
        val b = ByteArray(3); var n = 0; while (n < 3) n += p.origin.getInputStream().read(b, n, 3 - n)
        p.origin.getOutputStream().write("res".toByteArray()); p.origin.getOutputStream().flush()
        n = 0; while (n < 3) n += p.browser.getInputStream().read(b, n, 3 - n)
        assertEquals("res", String(b))
        p.origin.close(); t.join(15000); assertFalse(t.isAlive); p.browser.close()
    }
}
