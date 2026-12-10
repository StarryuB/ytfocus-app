package com.ytfocus.app.proxy

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * Trace (static, Tunnel.kt run/transfer, ProxyServer.kt stop/resetLive, LiveSockets): Stop and a network change close the CLIENT socket
 * (live.closeAll). The tunnel-up direction then ends at once, but the origin-to-browser direction only reads the origin: on a read timeout it
 * checks the idle clock (IDLE_MS = 300 s of silence) and never looks at whether either socket is closed. An origin that stays silent and
 * does not answer our half-close (a stalled stream, a dead old network) keeps the handler thread and the origin socket for up to 300 s after
 * the Stop. Product gap (resource held after Stop), not a wrong test. No filtering effect: nothing can reach the client.
 * RED: with the client closed from outside and the origin silent, Tunnel.run must return within a few poll steps (the poll is 1 s).
 * Expected at this commit: tunnelEndsWhenItsClientIsClosed FAILS (thread still alive after 5 s), the other two PASS (guards).
 * NOT compiled, NOT run.
 */
class TunnelClientClosedTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val lo = InetAddress.getLoopbackAddress()

    private fun pair(): Pair<Socket, Socket> = ServerSocket(0, 1, lo).use { ss ->
        val a = Socket(lo, ss.localPort); val b = ss.accept(); a to b
    }

    @Test fun tunnelEndsWhenItsClientIsClosed() {
        val (app, client) = pair()      /* client: the proxy's side of the browser connection */
        val (up, originFar) = pair()    /* up: the proxy's side of the origin connection; originFar stays silent and open */
        val t = thread(isDaemon = true, name = "tunnel-under-test") { Tunnel.run(client, client.getInputStream(), up, 60_000) }
        Thread.sleep(300)
        client.close()                  /* what ProxyServer.stop() and resetLive() do */
        t.join(5_000)
        val alive = t.isAlive
        runCatching { originFar.close() }; runCatching { up.close() }; runCatching { app.close() }
        assertFalse("the tunnel must end when its client side is closed, not wait for the 60 s idle limit", alive)
    }

    @Test fun tunnelStillCopiesWhileBothSidesAreOpen() {
        val (app, client) = pair()
        val (up, originFar) = pair()
        val t = thread(isDaemon = true, name = "tunnel-copy") { Tunnel.run(client, client.getInputStream(), up, 60_000) }
        app.getOutputStream().write("ping".toByteArray()); app.getOutputStream().flush()
        val got = ByteArray(4); originFar.soTimeout = 5_000
        var n = 0; while (n < 4) { val r = originFar.getInputStream().read(got, n, 4 - n); if (r < 0) break; n += r }
        assertTrue("bytes still pass through", n == 4 && String(got) == "ping")
        runCatching { app.close() }; runCatching { originFar.close() }
        t.join(5_000)
        runCatching { client.close() }; runCatching { up.close() }
    }

    @Test fun tunnelStillEndsOnOriginClose() {
        val (app, client) = pair()
        val (up, originFar) = pair()
        val t = thread(isDaemon = true, name = "tunnel-origin-close") { Tunnel.run(client, client.getInputStream(), up, 60_000) }
        Thread.sleep(200)
        originFar.close()
        t.join(5_000)
        val alive = t.isAlive
        runCatching { app.close() }; runCatching { client.close() }; runCatching { up.close() }
        assertFalse(alive)
    }
}
