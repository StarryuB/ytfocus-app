package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/* A QUIC flow to another site lives longer than the 5 min "known other" window. Forwarded packets must keep it alive. */
class QuicTtlTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ip = (203 shl 24) or (0 shl 16) or (113 shl 8) or 7
    private val min = 60_000L

    @Test fun activeQuicFlowOutlivesTheFirstWindow() {
        val s = YtIpSet(); s.learnOther(ip, 0)
        var t = 0L
        repeat(10) { t += 3 * min; assertEquals("at ${t / min} min", UdpAction.FORWARD, UdpPolicy.classify(ip, 443, s, t)) }
    }
    @Test fun idleAddressStillExpires() {
        val s = YtIpSet(); s.learnOther(ip, 0)
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(ip, 443, s, 6 * min))
    }
    @Test fun youtubeAddressIsNeverKeptAliveByForwarding() {
        val s = YtIpSet(); s.learn(ip, 0)
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(ip, 443, s, min))
    }
}
