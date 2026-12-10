package com.ytfocus.app.proxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Trace (static, from ProxyServer.kt:203-223, MitmFailPolicy.kt): CA not trusted + filter on. A rejected handshake is counted per host; the 3rd in 5 min
 * tunnels that host for 5 min (fail-open, CaTrustState.paused -> CERT_UNTRUSTED). When the 5 min end, `fails` is wiped, so the browser needs 3 more
 * rejected loads before the next pause: 3 broken connections every 10 min per host, for as long as the CA stays untrusted (a user who tapped "Not now").
 * RED: a repeat trip without any successful handshake in between tunnels 2x, 4x, ... up to 60 min. First trip stays 5 min (old tests pin it).
 * NOT compiled, NOT run.
 */
class MitmFailPolicyEscalationTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val h = "www.youtube.com"
    private val min = 60_000L

    private fun trip(p: MitmFailPolicy, at: Long) { repeat(3) { p.recordHandshakeFailure(h, at + it) } }

    @Test fun secondTripTunnelsTenMinutes() {
        val p = MitmFailPolicy()
        trip(p, 0)
        val t = 5 * min + 10
        assertFalse(p.shouldTunnel(h, t))
        trip(p, t)
        assertTrue(p.shouldTunnel(h, t + 10 * min - 1))
        assertFalse(p.shouldTunnel(h, t + 2 + 10 * min))
    }
    @Test fun thirdTripTwentyAndCapSixtyMinutes() {
        val p = MitmFailPolicy()
        var t = 0L
        val lens = ArrayList<Long>()
        repeat(6) {
            trip(p, t); val start = t + 2
            var d = 0L; while (p.shouldTunnel(h, start + d * min)) d++
            lens += d; t = start + d * min + 1
        }
        assertEquals(listOf(5L, 10L, 20L, 40L, 60L, 60L), lens)
    }
    @Test fun aSuccessfulHandshakeResetsTheEscalation() {
        val p = MitmFailPolicy()
        trip(p, 0); val t = 5 * min + 10
        p.shouldTunnel(h, t); p.recordHandshakeSuccess(h)
        trip(p, t)
        assertFalse(p.shouldTunnel(h, t + 5 * min + 10))
    }
    @Test fun installingTheCaResetsTheEscalation() {
        val p = MitmFailPolicy()
        trip(p, 0); val t = 5 * min + 10
        p.shouldTunnel(h, t); trip(p, t); p.clear()
        trip(p, t + 100)
        assertFalse(p.shouldTunnel(h, t + 100 + 5 * min + 10))
    }
    @Test fun firstTripStillFiveMinutes() {
        val p = MitmFailPolicy()
        trip(p, 0)
        assertTrue(p.shouldTunnel(h, 2 + 5 * min - 1)); assertFalse(p.shouldTunnel(h, 2 + 5 * min))
    }
}
