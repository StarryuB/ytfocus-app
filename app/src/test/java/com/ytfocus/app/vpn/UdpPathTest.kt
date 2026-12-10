package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/* lane/ytf-thread3: the UDP path. NOT COMPILED, NOT RUN (no JVM; no RED run happened). */
class UdpPathTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun ip(a: Int, b: Int, c: Int, d: Int) = (a shl 24) or (b shl 16) or (c shl 8) or d
    private val yt = ip(142, 250, 4, 91)
    private val other = ip(203, 0, 113, 7)
    private val idle = 30_000L          /* = YtVpnService.UDP_IDLE_MS (private; value copied) */
    private val sweepEvery = 5_000L     /* = the sweeper period in runTunLoop */

    private fun nat(closed: MutableList<Int> = mutableListOf(), failFor: Set<Int> = emptySet()) =
        UdpNat<Int>(64, idle, { if (it.srcPort in failFor) null else it.srcPort }, { closed += it })

    @Test fun maxUdpFlowsIs64() = assertEquals(64, com.ytfocus.app.vpn.YtVpnService.MAX_UDP_FLOWS)

    @Test fun idleFlowIsClosedAt30sAndNotBefore() {
        val closed = mutableListOf<Int>(); val n = nat(closed)
        n.get(UdpNat.Key(5000, other, 443), 0)
        assertEquals(0, n.sweep(29_999)); assertEquals(1, n.size)
        assertEquals(1, n.sweep(30_000)); assertEquals(0, n.size); assertEquals(listOf(5000), closed)
    }

    @Test fun withTheFiveSecondSweeperAnIdleFlowIsGoneWithin35s() {
        val closed = mutableListOf<Int>(); val n = nat(closed)
        n.get(UdpNat.Key(5000, other, 443), 3_000)          /* last packet at 3 s */
        var t = 0L; var gone = -1L
        while (t <= 60_000) { t += sweepEvery; n.sweep(t); if (n.size == 0) { gone = t; break } }
        assertTrue("closed at $gone ms", gone in 33_000..38_000)   /* 3 s + 30 s = 33 s, next sweep tick 35 s */
        assertEquals(listOf(5000), closed)
    }

    @Test fun aFlowThatKeepsSendingIsNotSweptAndAReplyAlsoKeepsItAlive() {
        val closed = mutableListOf<Int>(); val n = nat(closed); val k = UdpNat.Key(5000, other, 443)
        n.get(k, 0); n.get(k, 20_000); assertEquals(0, n.sweep(45_000))      /* sent at 20 s: idle 25 s */
        n.touch(k, 60_000); assertEquals(0, n.sweep(85_000)); assertEquals(1, n.sweep(90_000))
    }

    @Test fun the65thFlowDoesNotCrashAndTheTableStaysAt64() {
        val closed = mutableListOf<Int>(); val n = nat(closed)
        /* 64 flows over 8 source ports (8 each: under the per-port share of 16) */
        var t = 0L
        for (p in 0 until 8) for (d in 0 until 8) n.get(UdpNat.Key(6000 + p, other + d, 443), t++)
        assertEquals(64, n.size)
        val f = n.get(UdpNat.Key(7000, other, 443), t++)
        assertNotNull("the new flow is served", f)
        assertEquals("table still at the cap", 64, n.size)
        assertEquals("exactly one old flow (the least recently used, port 6000) was closed", listOf(6000), closed)
    }

    @Test fun when65thCannotBeOpenedItIsDroppedAndNothingLiveIsClosed() {
        val closed = mutableListOf<Int>(); val n = nat(closed, failFor = setOf(7000))
        var t = 0L
        for (p in 0 until 8) for (d in 0 until 8) n.get(UdpNat.Key(6000 + p, other + d, 443), t++)
        assertNull(n.get(UdpNat.Key(7000, other, 443), t++))
        assertEquals(64, n.size); assertTrue(closed.isEmpty())
    }

    /* ---- QUIC: UDP/443. Code read: UdpPolicy.classify + the tun loop's ICMP branch ---- */
    @Test fun quicToYoutubeGetsIcmpUnreachableSoChromeFallsBackToTcp() {
        val s = YtIpSet(); s.learn(yt, 0)
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(yt, 443, s, 1_000))
        assertEquals("other ports to a YouTube address too", UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(yt, 3478, s, 1_000))
    }
    @Test fun quicToAnAddressNeverSeenResolvedIsBlockedToo() {
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(other, 443, YtIpSet(), 1_000))
    }
    @Test fun quicToAnotherSiteResolvedThroughTheRelayIsForwarded() {
        val s = YtIpSet(); s.learnOther(other, 0)
        assertEquals(UdpAction.FORWARD, UdpPolicy.classify(other, 443, s, 1_000))
    }
    @Test fun anAddressLearnedAsBothYoutubeAndOtherIsStillBlocked() {
        val s = YtIpSet(); s.learn(yt, 0); s.learnOther(yt, 0)
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(yt, 443, s, 1_000))
    }
    @Test fun multicastAndLoopbackAreNeverForwarded() {
        val s = YtIpSet()
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(ip(224, 0, 0, 251), 5353, s, 0))
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(ip(127, 0, 0, 1), 443, s, 0))
        assertEquals(UdpAction.DNS, UdpPolicy.classify(other, 53, s, 0))
    }
}
