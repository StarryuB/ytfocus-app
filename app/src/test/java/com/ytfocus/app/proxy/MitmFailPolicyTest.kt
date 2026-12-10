package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test

class MitmFailPolicyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val h = "www.youtube.com"
    private val min = 60_000L

    @Test fun freshHostIsIntercepted() { assertFalse(MitmFailPolicy().shouldTunnel(h, 0)) }

    @Test fun threeQuickFailuresTunnelTheHostForFiveMinutes() {
        val p = MitmFailPolicy()
        assertFalse(p.recordHandshakeFailure(h, 0))
        assertFalse(p.recordHandshakeFailure(h, 1000))
        assertTrue(p.recordHandshakeFailure(h, 2000))
        assertTrue(p.shouldTunnel(h, 3000))
        assertEquals(listOf(h), p.tunnelledHosts(3000))
    }

    @Test fun tunnelLastsFiveMinutesThenInterceptsAgain() {
        val p = MitmFailPolicy()
        repeat(3) { p.recordHandshakeFailure(h, it * 1000L) }
        assertTrue(p.shouldTunnel(h, 2000 + 5 * min - 1))
        assertFalse(p.shouldTunnel(h, 2000 + 5 * min))
        assertTrue(p.tunnelledHosts(2000 + 5 * min).isEmpty())
    }

    @Test fun threeFailuresInFiveMinutesTunnelTheHost() {
        val p = MitmFailPolicy()
        assertFalse(p.recordHandshakeFailure(h, 0))
        assertFalse(p.recordHandshakeFailure(h, 2 * min))
        assertTrue(p.recordHandshakeFailure(h, 4 * min + 59_000))
        assertTrue(p.shouldTunnel(h, 4 * min + 60_000))
    }

    @Test fun slowFailuresOutsideTheFiveMinuteWindowDoNotTrip() {
        val p = MitmFailPolicy()
        assertFalse(p.recordHandshakeFailure(h, 0))
        assertFalse(p.recordHandshakeFailure(h, 3 * min))
        assertFalse(p.recordHandshakeFailure(h, 6 * min))
        assertFalse(p.shouldTunnel(h, 6 * min + 1))
    }

    @Test fun aSuccessfulHandshakeResetsTheCount() {
        val p = MitmFailPolicy()
        p.recordHandshakeFailure(h, 0); p.recordHandshakeFailure(h, 100)
        p.recordHandshakeSuccess(h)
        assertFalse(p.recordHandshakeFailure(h, 200))
        assertFalse(p.shouldTunnel(h, 300))
    }

    @Test fun hostsAreIndependent() {
        val p = MitmFailPolicy()
        repeat(3) { p.recordHandshakeFailure(h, it * 10L) }
        assertFalse(p.shouldTunnel("m.youtube.com", 100))
    }

    @Test fun failuresWhileTunnelledDoNotExtendOrRetrip() {
        val p = MitmFailPolicy()
        repeat(3) { p.recordHandshakeFailure(h, it * 10L) }
        assertFalse(p.recordHandshakeFailure(h, 1000))
        assertFalse(p.shouldTunnel(h, 20 + 5 * min))
    }
}
